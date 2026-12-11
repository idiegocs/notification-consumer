# Design

## Context

- `notification-consumer` es un proyecto Spring Boot 4.2.0 / Java 25 recién generado: solo `NotificationConsumerApplication`, `spring-boot-starter`, Lombok y un test `contextLoads`. Paquete raíz `com.dc.notification_consumer`.
- El productor es `../pet` (ver proposal.md - Why). Datos observados en su código y en el broker local:
  - `RabbitMessagingConfig` declara `DirectExchange notify.exchange` (durable), `Queue notify.messages` (durable, sin argumentos) y binding `notify.message`.
  - `RabbitMessagePublisher` serializa a mano `OutboundMessage(id, description, JsonNode detail)` con Jackson 3 (`tools.jackson`), `content-type: application/json`, `content-encoding: UTF-8`, `message-id = id`, persistente y **sin cabecera `__TypeId__`**.
  - El contenedor local es `rabbitmq:4-management` con 5672 y 15672 publicados; `GET /api/exchanges/%2F/notify.exchange` y `GET /api/queues/%2F/notify.messages` responden con `message_stats` (publish_in/out, deliver_get, ack, redeliver… con `*_details.rate`).
- Decisión del usuario (tras la tarea 2.2): el microservicio es **reactivo**, con Spring WebFlux (Netty) para HTTP y **Reactor RabbitMQ** para el consumo, en lugar de Spring MVC y `@RabbitListener`.
- `pet` es la referencia de estilo: records `@ConfigurationProperties` validados, puerto (interfaz) + adaptador `rabbit`, comentarios en español, `ProblemDetail` para errores, tests con Testcontainers.

## Goals / Non-Goals

**Goals:**
- Consumidor reactivo de `notify.messages` que solo registra en log, con la mensajería detrás de una interfaz para poder sustituir "registrar" por procesamiento real sin tocar el consumidor.
- Ningún hilo del event loop bloqueado: HTTP, cliente de management y consumo devuelven `Mono`/`Flux`.
- Endpoint de estadísticas que es un proxy fino y tipado de la API de management, sin estado propio.
- Actuator mínimo y versión SemVer visible en `/actuator/info`.

**Non-Goals:**
- Concurrencia configurable: se procesa un mensaje cada vez (`concatMap`) con un prefetch fijo.
- Reintentos del procesamiento de un mensaje, DLQ o deduplicación (sí se reintenta la conexión, ver D11).
- Automatizar el incremento de versión (no hay repositorio git ni pipeline): se valida el formato y el incremento es una tarea explícita de cada cambio.

## Decisions

### D1. Consumir la cola existente `notify.messages` (no una cola propia)
El productor publica con `mandatory` y ya enruta a `notify.messages`; consumir de ella hace que los mensajes acumulados se procesen y que varias instancias del consumidor se repartan el trabajo (competing consumers).
*Alternativa:* cola propia enlazada al mismo exchange (patrón pub/sub). Descartada: `notify.messages` seguiría acumulando mensajes sin consumidor y se duplicaría el almacenamiento.

### D2. Declarar la topología con la misma definición que `pet`
Beans `DirectExchange`/`Queue`/`Binding` durables sin argumentos (tarea 2.2), que el consumidor declara con `RabbitAdmin.initialize()` antes de empezar a consumir (D11): una sola definición de la topología. Así el consumidor puede arrancar primero. Cualquier diferencia (p. ej. añadir una DLX) provocaría un 406 `PRECONDITION_FAILED`; por eso se replica exactamente y cualquier cambio futuro de topología debe coordinarse con `pet`.

### D3. Conversión JSON con el `JsonMapper` de la aplicación
Reactor RabbitMQ entrega `Delivery` con el cuerpo en bytes; se convierte con `jsonMapper.readValue(body, InboundMessage.class)` (Jackson 3, el `JsonMapper` autoconfigurado), igual que el productor serializa a mano. `InboundMessage(String id, String description, JsonNode detail)` ignora propiedades desconocidas (`@JsonIgnoreProperties(ignoreUnknown = true)`, explícito aunque Jackson 3 ya no falle por defecto). El bean `JacksonJsonMessageConverter` de la tarea 2.2 se elimina: sin `@RabbitListener` no lo usa nadie.
*Alternativa:* seguir con `JacksonJsonMessageConverter` construyendo un `Message` de Spring AMQP. Descartada: conversión indirecta sin beneficio.

### D4. Mensajes inválidos: rechazar sin reencolar
Consumo con ack manual (`consumeManualAck`). Si el cuerpo no se puede convertir (`InvalidNotificationMessageException` del conversor, D14), se registra un error (id de mensaje AMQP y cuerpo truncado a 500 caracteres) y se hace `nack(requeue=false)`. Sin DLX el mensaje se pierde: aceptable en esta fase (proposal: fuera de alcance). Si falla el servicio, `nack(requeue=true)` para no perder el mensaje, pero solo una vez: si falla también en la reentrega (`Envelope.isRedeliver()`), `nack(requeue=false)` para que un mensaje envenenado no bloquee la cola en bucle (revisión de PR). En el log el mensaje se identifica por su request id validado, no por el message-id en bruto. En ningún caso el error corta el `Flux`: se gestiona por mensaje y se sigue con el siguiente.

### D5. Puerto `NotificationService` + implementación `LoggingNotificationService` (antes `NotificationHandler`, ver D14)
`NotificationService.handle(NotificationMessage)` devuelve `Mono<Void>`. El consumidor (`messaging.rabbit.ReactiveNotificationConsumer`) solo adapta `Delivery` → `NotificationMessage`, llama al servicio y hace ack al completar el `Mono`. La implementación inicial hace `log.info("Notificación recibida id={} description={} detail={}", …)` con `detail` serializado como JSON compacto. Sustituir el log por procesamiento real es cambiar la implementación.

### D6. Estadísticas: estructura por capas y cliente de la API de management con `WebClient`
Mismas capas que `pet` (petición del usuario):

| Paquete | Contenido |
|---|---|
| `controller` | `StatsController` (`GET /api/v1/stats`) |
| `service` | `ConsumptionStatsService`: compone la respuesta a partir del puerto |
| `dto` | respuesta pública: `ConsumptionStatsResponse`, `ExchangeStatsResponse`, `QueueStatsResponse` |
| `exception` | `ApiExceptionHandler` (`@RestControllerAdvice`, `ProblemDetail`) |
| `management` | puerto `BrokerStatsClient` (devuelve `Mono<ExchangeStats>` / `Mono<QueueStats>`, modelos del broker), sus excepciones `BrokerResourceNotFoundException` y `BrokerStatsUnavailableException`, y `ManagementProperties` + `ManagementConfig` |
| `management/rabbit` | adaptador `RabbitManagementClient` (`WebClient`) y los records que mapean el JSON de la API (snake_case) |

El servicio solo depende del puerto, así que se prueba con Mockito sin HTTP.
- `client.rabbit.RabbitManagementClient` (antes `management.rabbit`, ver D14) usa un `WebClient` construido desde el `WebClient.Builder` autoconfigurado (`spring-boot-starter-webclient`) y devuelve `Mono`, con `baseUrl = notification.management.url` y autenticación básica (`notification.management.username/password`, por defecto las mismas variables `RABBITMQ_USERNAME/PASSWORD`).
- Endpoints: `GET /api/exchanges/{vhost}/{name}` y `GET /api/queues/{vhost}/{name}`; el vhost sale de `spring.rabbitmq.virtual-host` (por defecto `/`) y se pasa como variable de URI para que se codifique como `%2F`.
- Se mapean a records internos tolerantes (`message_stats` y sus `*_details` pueden faltar → 0), y el servicio `ConsumptionStatsService` compone la respuesta pública `ConsumptionStatsResponse(exchange, queue, collectedAt)`. Los nombres JSON públicos (camelCase) quedan desacoplados de los del broker (snake_case).
- `delivered` = `deliver_get` (incluye entregas por push y `basic.get`), `deliverRate` = `deliver_get_details.rate`.
- Timeouts con `spring.http.clients.connect-timeout` y `read-timeout` = 5s (es el único cliente HTTP de la app).
- Las dos llamadas se hacen en paralelo con `Mono.zip`: sin bloqueo, no cuesta nada.
*Alternativa:* `Hop` (cliente Java de la API de management) o `RabbitAdmin.getQueueInfo` por AMQP. Descartadas: Hop añade dependencia para dos GET; AMQP solo da profundidad y consumidores, no estadísticas del exchange.

### D7. Errores del endpoint con `ProblemDetail`
`exception.ApiExceptionHandler` (`@RestControllerAdvice`, WebFlux):
- 404 del broker → `BrokerResourceNotFoundException(tipo, nombre)` → 404 con `detail` "No existe la cola 'notify.messages' en el broker".
- `WebClientRequestException` (timeout/conexión), 401/403, 5xx → `BrokerStatsUnavailableException` → 503 con texto genérico; la causa se registra en log (WARN) con la URL, nunca en la respuesta.

### D8. Actuator como en `pet`
`management.endpoints.web.exposure.include: health,info`, `management.endpoint.health.show-components: always` (sin `show-details`), `management.info.os.enabled`. De Java solo se publica la versión (`java.version`, p. ej. `25.0.1`) con un `InfoContributor` propio en lugar del de Spring Boot (`management.info.java.enabled: false`), que añade jvm, vendor y runtime: el dato relevante de `info` es la versión del componente (`build.version`). El health indicator `rabbit` lo aporta Spring Boot al tener `spring-boot-starter-rabbitmq` (D11), sobre su propia conexión al mismo broker. El fallo de `/api/v1/stats` no afecta al health (no se añade indicador de management: un plugin caído no debe marcar el servicio como DOWN).

### D9. Versión y build-info
- `spring-boot-maven-plugin` con goal `build-info` → `META-INF/build-info.properties` → sección `build` de `/actuator/info` (name, artifact, group, version, time). Se rellena `<name>` del pom (hoy vacío) con `notification-consumer`.
- `maven-enforcer-plugin` con `requireProperty` sobre `project.version` y regex SemVer `^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(-[0-9A-Za-z.-]+)?(\+[0-9A-Za-z.-]+)?$`, en fase `validate`.
- Versión `0.1.0-SNAPSHOT`: primera funcionalidad (MINOR) y aún 0.x porque la API no se considera estable.
- La regla de incremento se documenta en un `CHANGELOG.md` (formato Keep a Changelog) con la entrada `0.1.0`.

### D10. Estrategia de tests: mayoría unitarios con Mockito, integración mínima y separada
- **Unitarios (`*Test`, surefire, `./mvnw test`)**: sin Docker ni broker. Mockito para colaboradores (`Receiver` de Reactor RabbitMQ, `AcknowledgableDelivery`, `RabbitAdmin`, `NotificationHandler`, `BrokerStatsClient`, `ConsumptionStatsService`), `StepVerifier` (`reactor-test`, con tiempo virtual para los reintentos), `@WebFluxTest` + `WebTestClient` + `@MockitoBean` para el controlador, `WebClient` con un `ExchangeFunction` simulado para el cliente HTTP, `ApplicationContextRunner` para validar propiedades y `OutputCaptureExtension` para el log. La conversión usa el `JsonMapper` real con cuerpos como los de `pet`.
- **Integración (`*IT`, failsafe, `./mvnw verify`)**: Testcontainers `rabbitmq:4-management`, solo para lo que exige un broker real: topología compatible con `pet`, consumo extremo a extremo con rechazo sin reencolar, estadísticas contra la API de management real y health de Actuator.
- Ningún test unitario puede conectar con el RabbitMQ de desarrollo (`localhost:5672`), porque consumiría los mensajes reales de `notify.messages`. Los tests unitarios que levantan contexto Spring fijan `spring.rabbitmq.port` y `notification.management.url` a un puerto cerrado.
*Alternativa:* todo con Testcontainers. Descartada por el usuario: `./mvnw test` debe ser rápido y no depender de Docker.

### D11. Consumo con Reactor RabbitMQ
- Dependencia `io.projectreactor.rabbitmq:reactor-rabbitmq` **1.5.6** (versión fijada: ya no está en el BOM de Reactor que gestiona Spring Boot 4).
- Se mantiene `spring-boot-starter-rabbitmq` solo para: propiedades `spring.rabbitmq.*` y `RabbitConnectionDetails` (que también usa `@ServiceConnection` de Testcontainers), `RabbitAdmin` para declarar la topología (D2) y el health indicator `rabbit` (D8). No hay `@RabbitListener`.
- `ReceiverOptions` reutiliza la `com.rabbitmq.client.ConnectionFactory` que Spring Boot configura dentro de su `CachingConnectionFactory` (credenciales, vhost, SSL, heartbeat y timeouts de `spring.rabbitmq.*`) y abre la conexión contra todas las direcciones de `RabbitConnectionDetails` (failover), con la suscripción de conexión en `Schedulers.boundedElastic()`. Sin recuperación automática del cliente: la reconexión la hace el reintento del consumidor (revisión de PR: antes se construía una factoría propia sin SSL ni direcciones adicionales).
- El reintento (`retryWhen(Retry.backoff(∞, 1 s).maxBackoff(30 s).transientErrors(true))`) cubre también que el broker cierre el consumo (el `Flux` de entregas termina): se convierte en error y se reintenta. Cada mensaje procesado se emite para que la espera vuelva a empezar.
- `ReactiveNotificationConsumer` implementa `SmartLifecycle`: en `start()` se suscribe a `Mono.fromRunnable(rabbitAdmin::initialize).subscribeOn(boundedElastic).thenMany(receiver.consumeManualAck(queue, qos 10)).concatMap(procesar)`; en `stop()` hace `dispose()` del flujo y cierra el `Receiver`.
- Broker no disponible o conexión perdida: el flujo completo se reintenta con `retryWhen(Retry.backoff(∞, 1 s).maxBackoff(30 s))`, registrando cada fallo en WARN. La aplicación arranca igualmente.
*Alternativas:* `@RabbitListener` devolviendo `Mono` (descartada por el usuario: quiere consumo reactivo de extremo a extremo); declarar la topología con `Sender.declare*` de Reactor RabbitMQ (descartada: duplicaría la definición de la tarea 2.2).

### D12. Logging con Log4j2, patrón legible y request id
- Log4j2 en lugar de Logback: se excluye `spring-boot-starter-logging` de `spring-boot-starter` y se añade `spring-boot-starter-log4j2`. El código sigue usando SLF4J (`@Slf4j` de Lombok).
- `log4j2.xml` (no `log4j2-spring.xml`: así también lo usan los tests unitarios sin Spring, que sin configuración solo verían ERROR) con dos appenders y el mismo `PatternLayout` (petición del usuario: patrón legible en ambos, sin JSON):
  `%d{yyyy-MM-dd'T'HH:mm:ss.SSSXXX} %-5level [%t] [%X{requestId}] %c{1.}:%L - %m%n%ex`
  En consola el nivel va coloreado (`%highlight`); el archivo no lleva códigos ANSI.
- Archivo `${LOG_PATH}/notification-consumer.log` (`logging.file.path`, por defecto `logs`; sin Spring, `logs`), `RollingFile` diario y por tamaño (10 MB), conservando 7 archivos comprimidos. `logs/` se ignora en git.
- `%L` (línea) exige calcular la ubicación de cada llamada; el coste es aceptable para el volumen de este servicio y se pidió expresamente.
- Request id en MDC con la clave `requestId`, propagado por el contexto de Reactor con `io.micrometer:context-propagation`: `logging.RequestIdContext.install()` registra en `ContextRegistry` un accessor que enlaza la clave `requestId` del contexto con el MDC y llama a `Hooks.enableAutomaticContextPropagation()`. Se activa desde código (idempotente) y no con `spring.reactor.context-propagation`, para que funcione igual en los tests sin Spring. Así el valor sigue en el MDC aunque la cadena cambie de hilo.
  - HTTP: `RequestIdWebFilter` (primer `WebFilter`) toma `X-Request-Id` si es válido o genera un UUID, lo añade a la respuesta y lo escribe en el contexto de Reactor.
  - Mensajes: el consumidor (tarea 2.4) hace `contextWrite` con el `message-id` AMQP (o un UUID) para cada mensaje.
*Alternativa:* structured logging de Spring Boot (ECS/Logstash en JSON). Descartada por el usuario: quiere un patrón legible también en archivo.

### D12b. Mensajes de log sin saltos de línea
El patrón usa `%enc{%m}{CRLF}`: los saltos de línea de un mensaje (por ejemplo, de la `description` o del cuerpo de un mensaje recibido) se escriben escapados, así que nadie que publique en la cola puede falsificar líneas de log (revisión de PR).

### D13. Documentación OpenAPI con springdoc (como `pet`)
- `org.springdoc:springdoc-openapi-starter-webflux-ui` (propiedad `springdoc.version` = 3.2.1, la de `pet`, variante WebFlux).
- `config.OpenApiConfig`: título, descripción y `info.version` desde `BuildProperties` (o `desconocida` si no hay build-info), igual que `pet`.
- `StatsController` anotado con `@Operation` y `@ApiResponse` (200 con `ConsumptionStatsResponse`, 404 y 503 con `ProblemDetail` en `application/problem+json`).
- Un `OperationCustomizer` añade a todas las operaciones el parámetro de cabecera opcional `X-Request-Id` (D12), para que se vea y se pueda probar desde Swagger UI.
- `/v3/api-docs` y `/swagger-ui.html` sin autenticación, como el resto de la API (fuera de alcance).

### D14. Paquetes por capas y SOLID (como `pet`)
Estructura de paquetes de `com.dc.notification_consumer`:
- `config`: configuración y `@ConfigurationProperties` (`MessagingProperties`, `ManagementProperties`), `ClockConfig`, `OpenApiConfig`, `RequestIdConfig`.
- `controller`, `dto`, `mapper` (modelo → DTO), `exception` (excepciones de negocio y `ApiExceptionHandler`).
- `model`: `NotificationMessage`, `ConsumptionStats`, `ExchangeStats`, `QueueStats`.
- `service`: `ConsumptionStatsService`, `NotificationService` (interfaz) y `LoggingNotificationService`.
- `client`: `BrokerStatsClient` (puerto); `client.rabbit`: adaptador de la API de management.
- `messaging`: `NotificationMessageConverter` (puerto) y su implementación JSON (no depende de RabbitMQ; un cuerpo inválido es `InvalidNotificationMessageException`); `messaging.rabbit`: consumidor, `ReceiverFactory` y configuración de topología (`RabbitTopologyConfig`) y conexión (`RabbitReceiverConfig`).
- `logging` (request id) y `monitoring` (contribuidores de Actuator).

Principios aplicados:
- **S**: el consumidor solo orquesta recibir → convertir → procesar → confirmar; la conversión va en su propia clase; la topología y la conexión, en configuraciones separadas; el mapeo a DTO, en un mapper.
- **O/D**: el servicio y el consumidor dependen de interfaces (`BrokerStatsClient`, `NotificationService`, `NotificationMessageConverter`, `ReceiverFactory`, `AmqpAdmin`); el servicio de estadísticas devuelve modelo, no DTOs de la API.
- La propagación del request id se activa en un único punto (`RequestIdConfig`), no desde constructores.

## Risks / Trade-offs
- [Reactor RabbitMQ sin versiones desde 2023 y fuera del BOM de Spring Boot] → Versión fijada; el test de integración de consumo detecta incompatibilidades con `reactor-core`/`amqp-client` de Spring Boot 4. Si se rompe, la alternativa es `@RabbitListener` con `Mono`.
- [Dos conexiones AMQP por instancia (la del consumidor reactivo y la de Spring para topología y health)] → Aceptable; el health refleja la disponibilidad del broker, no la del flujo de consumo, y el flujo registra sus propios fallos.

- [Pérdida de mensajes inválidos sin DLX] → Se registra el cuerpo (truncado) y las propiedades en el log de error; DLQ en un cambio posterior coordinado con `pet`.
- [Divergencia de topología con `pet` → 406 al arrancar] → Test de integración que declara la topología de `pet` primero y comprueba que el consumidor arranca y consume.
- [La API de management expone credenciales en config] → Mismas variables de entorno que AMQP; nada se devuelve en respuestas de error.
- [Estadísticas del broker no son "lo consumido por esta app"] → Si hay otros consumidores en la cola, `delivered/acknowledged` los incluyen; queda documentado en la descripción OpenAPI/Javadoc del endpoint.
- [Plugin de management deshabilitado en otros entornos] → El endpoint responde 503 y el consumo sigue funcionando (requisito de independencia).
- [`/api/v1/stats` sin autenticación] → Fuera de alcance; solo uso local.
- [Jackson 3 y propiedades desconocidas] → Test explícito con campo extra.
- [Request id perdido en logs fuera de la cadena reactiva (Netty, arranque, hilos propios)] → Campo vacío en esas líneas; test que cambia de hilo dentro de la petición y comprueba el id.
- [Ack manual mal gestionado → mensajes sin confirmar bloqueados en la cola] → Tests unitarios que verifican `ack`/`nack` de cada caso y test de integración que comprueba la cola vacía.

## Migration Plan

Despliegue nuevo, sin migración. Requisitos: broker con plugin `rabbitmq_management` y credenciales con tag `monitoring` (o `administrator`, como `guest`). Rollback: parar el consumidor; los mensajes vuelven a acumularse en `notify.messages` sin pérdida.

## Open Questions

Ninguna. Nota: `server.port` se fija en `8081` (sobrescribible con `SERVER_PORT`) para que el servicio pueda correr a la vez que `pet` (8080) en la misma máquina.
