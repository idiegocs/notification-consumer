# Design

## Context

- `notification-consumer` es un proyecto Spring Boot 4.2.0 / Java 25 recién generado: solo `NotificationConsumerApplication`, `spring-boot-starter`, Lombok y un test `contextLoads`. Paquete raíz `com.dc.notification_consumer`.
- El productor es `../pet` (ver proposal.md - Why). Datos observados en su código y en el broker local:
  - `RabbitMessagingConfig` declara `DirectExchange notify.exchange` (durable), `Queue notify.messages` (durable, sin argumentos) y binding `notify.message`.
  - `RabbitMessagePublisher` serializa a mano `OutboundMessage(id, description, JsonNode detail)` con Jackson 3 (`tools.jackson`), `content-type: application/json`, `content-encoding: UTF-8`, `message-id = id`, persistente y **sin cabecera `__TypeId__`**.
  - El contenedor local es `rabbitmq:4-management` con 5672 y 15672 publicados; `GET /api/exchanges/%2F/notify.exchange` y `GET /api/queues/%2F/notify.messages` responden con `message_stats` (publish_in/out, deliver_get, ack, redeliver… con `*_details.rate`).
- `pet` es la referencia de estilo: records `@ConfigurationProperties` validados, puerto (interfaz) + adaptador `rabbit`, comentarios en español, `ProblemDetail` para errores, tests con Testcontainers.

## Goals / Non-Goals

**Goals:**
- Consumidor de `notify.messages` que solo registra en log, con la mensajería detrás de una interfaz para poder sustituir "registrar" por procesamiento real sin tocar el listener.
- Endpoint de estadísticas que es un proxy fino y tipado de la API de management, sin estado propio.
- Actuator mínimo y versión SemVer visible en `/actuator/info`.

**Non-Goals:**
- Concurrencia o prefetch ajustados: se usan los valores por defecto del contenedor.
- Reintentos con backoff, DLQ o deduplicación.
- Automatizar el incremento de versión (no hay repositorio git ni pipeline): se valida el formato y el incremento es una tarea explícita de cada cambio.

## Decisions

### D1. Consumir la cola existente `notify.messages` (no una cola propia)
El productor publica con `mandatory` y ya enruta a `notify.messages`; consumir de ella hace que los mensajes acumulados se procesen y que varias instancias del consumidor se repartan el trabajo (competing consumers).
*Alternativa:* cola propia enlazada al mismo exchange (patrón pub/sub). Descartada: `notify.messages` seguiría acumulando mensajes sin consumidor y se duplicaría el almacenamiento.

### D2. Declarar la topología con la misma definición que `pet`
Beans `DirectExchange`/`Queue`/`Binding` durables sin argumentos, creados por el `RabbitAdmin` autoconfigurado. Así el consumidor puede arrancar primero. Cualquier diferencia (p. ej. añadir una DLX) provocaría un 406 `PRECONDITION_FAILED`; por eso se replica exactamente y cualquier cambio futuro de topología debe coordinarse con `pet`.

### D3. Conversión JSON con `JacksonJsonMessageConverter` y tipo inferido
Se registra un bean `JacksonJsonMessageConverter` (Jackson 3; el de Jackson 2 está deprecado en Spring AMQP 4) que Spring Boot aplica a la factoría de listeners. Como el productor no envía `__TypeId__`, el convertidor usa el tipo del parámetro del `@RabbitListener` (`InboundMessage(String id, String description, JsonNode detail)`, con `@JsonIgnoreProperties(ignoreUnknown = true)` o la configuración por defecto de Jackson 3, que ya no falla con propiedades desconocidas — se verificará en test).
*Alternativa:* recibir `Message` y deserializar a mano como hace el productor. Descartada: más código y se pierde el manejo estándar de errores de conversión.

### D4. Mensajes inválidos: rechazar sin reencolar
Un fallo de conversión es `MessageConversionException`, que el `ConditionalRejectingErrorHandler` por defecto considera fatal → `basic.reject(requeue=false)` y log de error. Sin DLX el mensaje se pierde: aceptable en esta fase (proposal: fuera de alcance). Excepciones del servicio de log (no esperables) siguen el comportamiento por defecto (reencolar); se deja así para no ocultar fallos reales.

### D5. Puerto `NotificationHandler` + implementación `LoggingNotificationHandler`
El listener (`rabbit.NotificationListener`) solo adapta AMQP → `InboundMessage` y llama a `NotificationHandler.handle(...)`. La implementación inicial hace `log.info("Notificación recibida id={} description={} detail={}", …)` con `detail` serializado como JSON compacto. Sustituir el log por procesamiento real es cambiar la implementación.

### D6. Estadísticas: cliente de la API de management con `RestClient`
- `stats.RabbitManagementClient` usa un `RestClient` construido desde el `RestClient.Builder` autoconfigurado (`spring-boot-starter-restclient`) con `baseUrl = notification.management.url` y autenticación básica (`notification.management.username/password`, por defecto las mismas variables `RABBITMQ_USERNAME/PASSWORD`).
- Endpoints: `GET /api/exchanges/{vhost}/{name}` y `GET /api/queues/{vhost}/{name}`; el vhost sale de `spring.rabbitmq.virtual-host` (por defecto `/`) y se pasa como variable de URI para que se codifique como `%2F`.
- Se mapean a records internos tolerantes (`message_stats` y sus `*_details` pueden faltar → 0), y el servicio `ConsumptionStatsService` compone la respuesta pública `ConsumptionStats(exchange, queue, collectedAt)`. Los nombres JSON públicos (camelCase) quedan desacoplados de los del broker (snake_case).
- `delivered` = `deliver_get` (incluye entregas por push y `basic.get`), `deliverRate` = `deliver_get_details.rate`.
- Timeouts con `spring.http.clients.connect-timeout` y `read-timeout` = 5s (es el único cliente HTTP de la app).
- Las dos llamadas se hacen secuencialmente: el coste (dos peticiones locales) no justifica paralelizar.
*Alternativa:* `Hop` (cliente Java de la API de management) o `RabbitAdmin.getQueueInfo` por AMQP. Descartadas: Hop añade dependencia para dos GET; AMQP solo da profundidad y consumidores, no estadísticas del exchange.

### D7. Errores del endpoint con `ProblemDetail`
`@RestControllerAdvice` en el paquete `stats`:
- 404 del broker → excepción `StatsResourceNotFoundException(tipo, nombre)` → 404 con `detail` "No existe la cola 'notify.messages' en el broker".
- `ResourceAccessException` (timeout/conexión), 401/403, 5xx → `StatsUnavailableException` → 503 con texto genérico; la causa se registra en log (WARN) con la URL, nunca en la respuesta.

### D8. Actuator como en `pet`
`management.endpoints.web.exposure.include: health,info`, `management.endpoint.health.show-components: always` (sin `show-details`), `management.info.java.enabled` y `os.enabled`. El health indicator `rabbit` lo aporta Spring Boot al tener AMQP. El fallo de `/api/v1/stats` no afecta al health (no se añade indicador de management: un plugin caído no debe marcar el servicio como DOWN).

### D9. Versión y build-info
- `spring-boot-maven-plugin` con goal `build-info` → `META-INF/build-info.properties` → sección `build` de `/actuator/info` (name, artifact, group, version, time). Se rellena `<name>` del pom (hoy vacío) con `notification-consumer`.
- `maven-enforcer-plugin` con `requireProperty` sobre `project.version` y regex SemVer `^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(-[0-9A-Za-z.-]+)?(\+[0-9A-Za-z.-]+)?$`, en fase `validate`.
- Versión `0.1.0-SNAPSHOT`: primera funcionalidad (MINOR) y aún 0.x porque la API no se considera estable.
- La regla de incremento se documenta en un `CHANGELOG.md` (formato Keep a Changelog) con la entrada `0.1.0`.

### D10. Estrategia de tests: mayoría unitarios con Mockito, integración mínima y separada
- **Unitarios (`*Test`, surefire, `./mvnw test`)**: sin Docker ni broker. Mockito para colaboradores (`NotificationHandler`, `RabbitManagementClient`, `ConsumptionStatsService`), `@WebMvcTest` + `@MockitoBean` para el controlador, `MockRestServiceServer` para el cliente HTTP, `ApplicationContextRunner` para validar propiedades, `OutputCaptureExtension` para el log, y el `JacksonJsonMessageConverter` real con `Message` construidos como los de `pet` para probar la conversión (válido, campo extra, cuerpo inválido → `MessageConversionException`).
- **Integración (`*IT`, failsafe, `./mvnw verify`)**: Testcontainers `rabbitmq:4-management`, solo para lo que exige un broker real: topología compatible con `pet`, consumo extremo a extremo con rechazo sin reencolar, estadísticas contra la API de management real y health de Actuator.
- Ningún test unitario puede conectar con el RabbitMQ de desarrollo (`localhost:5672`), porque consumiría los mensajes reales de `notify.messages`. Los tests unitarios que levantan contexto Spring fijan `spring.rabbitmq.port` y `notification.management.url` a un puerto cerrado.
*Alternativa:* todo con Testcontainers. Descartada por el usuario: `./mvnw test` debe ser rápido y no depender de Docker.

## Risks / Trade-offs

- [Pérdida de mensajes inválidos sin DLX] → Se registra el cuerpo (truncado) y las propiedades en el log de error; DLQ en un cambio posterior coordinado con `pet`.
- [Divergencia de topología con `pet` → 406 al arrancar] → Test de integración que declara la topología de `pet` primero y comprueba que el consumidor arranca y consume.
- [La API de management expone credenciales en config] → Mismas variables de entorno que AMQP; nada se devuelve en respuestas de error.
- [Estadísticas del broker no son "lo consumido por esta app"] → Si hay otros consumidores en la cola, `delivered/acknowledged` los incluyen; queda documentado en la descripción OpenAPI/Javadoc del endpoint.
- [Plugin de management deshabilitado en otros entornos] → El endpoint responde 503 y el consumo sigue funcionando (requisito de independencia).
- [`/api/v1/stats` sin autenticación] → Fuera de alcance; solo uso local.
- [Jackson 3 y propiedades desconocidas] → Test explícito con campo extra.

## Migration Plan

Despliegue nuevo, sin migración. Requisitos: broker con plugin `rabbitmq_management` y credenciales con tag `monitoring` (o `administrator`, como `guest`). Rollback: parar el consumidor; los mensajes vuelven a acumularse en `notify.messages` sin pérdida.

## Open Questions

Ninguna. Nota: `server.port` se fija en `8081` (sobrescribible con `SERVER_PORT`) para que el servicio pueda correr a la vez que `pet` (8080) en la misma máquina.
