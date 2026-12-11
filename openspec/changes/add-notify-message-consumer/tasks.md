# Tasks

## 1. Build, dependencias y versión

- [x] 1.1 En `pom.xml`: versión `0.1.0-SNAPSHOT`, `<name>notification-consumer</name>`, dependencias `spring-boot-starter-rabbitmq`, `spring-boot-starter-webmvc`, `spring-boot-starter-restclient`, `spring-boot-starter-actuator`, `spring-boot-starter-validation` y de test `spring-boot-starter-rabbitmq-test`, `spring-boot-starter-webmvc-test`, `spring-boot-testcontainers`, `testcontainers-rabbitmq`, `testcontainers-junit-jupiter` (mismas coordenadas que `../pet/pom.xml`); verificar con `./mvnw -q dependency:resolve` sin errores.
- [x] 1.2 Añadir goal `build-info` al `spring-boot-maven-plugin` y `maven-enforcer-plugin` con `requireProperty` de `project.version` y la regex SemVer de design.md D9; verificar que `./mvnw -q validate` pasa con `0.1.0-SNAPSHOT` y que cambiando temporalmente la versión a `1.0` el build falla con el mensaje de SemVer (revertir después).
- [ ] 1.3 Crear `CHANGELOG.md` (Keep a Changelog) con la política de incremento MAJOR/MINOR/PATCH de la spec `service-monitoring` y una sección `[Unreleased]` vacía, que cada grupo siguiente rellena con lo que añade; verificar que el fichero existe.
- [ ] 1.4 Crear `TestcontainersConfiguration` (`@TestConfiguration` con `RabbitMQContainer("rabbitmq:4-management")` y `@ServiceConnection`), al estilo de `../pet`, y adaptar `NotificationConsumerApplicationTests` para importarla; verificar con `./mvnw test -Dtest=NotificationConsumerApplicationTests` (Docker en marcha).

## 2. Consumo de mensajes (spec `notification-message-consumption`)

- [ ] 2.1 `application.yaml`: `spring.rabbitmq.*` (host, port, `RABBITMQ_USERNAME/PASSWORD` con defecto `guest`, `connection-timeout: 5s`), `notification.messaging.{exchange,queue,routing-key}` y `server.port: ${SERVER_PORT:8081}`; crear `messaging.MessagingProperties` (record `@Validated @ConfigurationProperties("notification.messaging")`, `@NotBlank`) y `MessagingConfig` que lo registra; verificar con un test de contexto que con una propiedad vacía el arranque falla.
- [ ] 2.2 `messaging.rabbit.RabbitMessagingConfig`: beans `DirectExchange` durable, `Queue` durable sin argumentos y `Binding` (design D2) más el bean `JacksonJsonMessageConverter` (D3); verificar con test de integración (Testcontainers) que tras arrancar existen exchange, cola y binding, y que arranca sin error si la topología ya la creó antes un `RabbitAdmin` con la definición de `pet`.
- [ ] 2.3 Modelo `messaging.InboundMessage(String id, String description, JsonNode detail)`, puerto `messaging.NotificationHandler` e implementación `LoggingNotificationHandler` (log INFO con id, description y detail en JSON compacto, D5); verificar con test unitario usando `OutputCaptureExtension` que el log contiene `a1`, `Alta` y `{"petId":7}`.
- [ ] 2.4 `messaging.rabbit.NotificationListener` con `@RabbitListener(queues = "${notification.messaging.queue}")` que delega en `NotificationHandler`; verificar con test de integración que publicar en `notify.exchange`/`notify.message` un mensaje con los bytes y propiedades que usa `pet` (sin `__TypeId__`) produce la línea de log y deja la cola vacía, y que un mensaje con campo `extra` se procesa igual.
- [ ] 2.5 Mensajes inválidos (D4): verificar con test de integración que un cuerpo `esto no es json` genera log de error, no vuelve a la cola (`messages` = 0 tras el rechazo) y un mensaje válido posterior se registra; si el rechazo no es definitivo con la configuración por defecto, añadir el `ErrorHandler` necesario.
- [ ] 2.6 Arranque sin broker: verificar con un test de contexto apuntando a un puerto sin broker (`spring.rabbitmq.port` libre) que la aplicación arranca y que el listener queda reintentando sin excepción fatal.
- [ ] 2.7 Añadir a `[Unreleased]` del `CHANGELOG.md` el consumidor de `notify.messages` (log de mensajes, descarte de inválidos, arranque sin broker); verificar la entrada.

## 3. Estadísticas de consumo (spec `broker-consumption-stats`)

- [ ] 3.1 `application.yaml`: `notification.management.{url,username,password}` (por defecto `http://localhost:15672` y las mismas variables que AMQP) y `spring.http.clients.connect-timeout`/`read-timeout: 5s`; crear `stats.ManagementProperties` validado; verificar con test de contexto que la URL vacía impide arrancar.
- [ ] 3.2 `stats.RabbitManagementClient` con `RestClient` (D6): `GET /api/exchanges/{vhost}/{name}` y `/api/queues/{vhost}/{name}` con basic auth y vhost de `spring.rabbitmq.virtual-host`, mapeando a records internos con contadores/tasas ausentes = 0; traducir 404 a `StatsResourceNotFoundException` y timeouts, errores de conexión, 401/403 y 5xx a `StatsUnavailableException` (D7); verificar con tests unitarios con `MockRestServiceServer` (respuesta real capturada del broker local, `message_stats` ausente, 404, 401, 500) y que la URL lleva `%2F`.
- [ ] 3.3 `stats.ConsumptionStatsService` y records públicos `ConsumptionStats(exchange, queue, collectedAt)`, `ExchangeStats(name, type, publishedIn, publishedOut, publishInRate, publishOutRate)`, `QueueStats(name, messages, messagesReady, messagesUnacknowledged, consumers, delivered, acknowledged, redelivered, deliverRate, ackRate)`; verificar con test unitario el mapeo campo a campo (`delivered` = `deliver_get`) y `collectedAt` con un `Clock` fijo.
- [ ] 3.4 `stats.StatsController` (`GET /api/v1/stats`) y `StatsExceptionHandler` con `ProblemDetail` 404/503 sin URL ni usuario del broker; Javadoc del endpoint aclarando que los contadores son del broker e incluyen a otros consumidores; verificar con test `@WebMvcTest` los casos 200, 404 (detail con el nombre de la cola) y 503 (cuerpo sin `localhost:15672` ni el usuario).
- [ ] 3.5 Test de integración con Testcontainers (`rabbitmq:4-management`, URL de management del contenedor): consultar, publicar 3 mensajes en el exchange, volver a consultar y comprobar que `publishedIn` sube en 3 y `consumers` ≥ 1; y con la URL de management apuntando a un puerto cerrado, `GET /api/v1/stats` responde 503 mientras un mensaje publicado se sigue registrando en el log. Nota: los contadores de management se refrescan cada ~5 s; esperar con Awaitility.
- [ ] 3.6 Añadir a `[Unreleased]` del `CHANGELOG.md` el endpoint `GET /api/v1/stats` (campos, 404/503, requisito del plugin de management); verificar la entrada.

## 4. Actuator y versión (spec `service-monitoring`)

- [ ] 4.1 `application.yaml`: `management.endpoints.web.exposure.include: health,info`, `management.endpoint.health.show-components: always`, `management.info.java.enabled` y `management.info.os.enabled` (D8); verificar con test de integración que `/actuator/health` da 200 `UP` con `components.rabbit.status` = `UP` y sin `details`, que `/actuator/env` y `/actuator/beans` dan 404.
- [ ] 4.2 Verificar con test de integración que `/actuator/info` incluye `java`, `os` y `build` con `build.artifact` = `notification-consumer` y `build.version` igual a la versión del pom (leída de `BuildProperties`), tras `./mvnw package`.
- [ ] 4.3 Verificar con un test de contexto sin broker que `/actuator/health` responde 503 con `components.rabbit.status` = `DOWN`.
- [ ] 4.4 Añadir a `[Unreleased]` del `CHANGELOG.md` Actuator (`health`, `info` con versión) y la validación SemVer del build; verificar la entrada.

## 5. Verificación integrada

- [ ] 5.1 Ejecutar `./mvnw verify` completo con Docker y comprobar que todos los tests pasan y el enforcer valida la versión.
- [ ] 5.2 Prueba manual contra el entorno local: arrancar `pet` y este servicio (`./mvnw spring-boot:run`, puerto 8081), enviar un `POST` a `pet` en `/api/v1/messages`, comprobar la línea INFO en el log del consumidor, `GET http://localhost:8081/api/v1/stats` con contadores coherentes y `GET http://localhost:8081/actuator/info` con `build.version` = `0.1.0-SNAPSHOT`.

## 6. Versión, CHANGELOG y revisión de PR

- [ ] 6.1 Marcar la versión semánticamente: decidir el incremento según la política (este cambio añade funcionalidad compatible → MINOR, `0.1.0`), fijar `<version>0.1.0</version>` en `pom.xml` (sin `-SNAPSHOT`); verificar con `./mvnw -q validate` y que `/actuator/info` (o `target/classes/META-INF/build-info.properties` tras `./mvnw package`) muestra `0.1.0`.
- [ ] 6.2 Cerrar el `CHANGELOG.md`: mover `[Unreleased]` a `## [0.1.0] - <fecha>` con las secciones `Added` (consumidor de `notify.messages` con log, `GET /api/v1/stats`, Actuator `health`/`info` con versión, validación SemVer) y `Notes` (requisito del plugin `rabbitmq_management`, puerto 8081, mensajes inválidos descartados sin DLQ); verificar que cada requisito de las tres specs tiene reflejo en la entrada.
- [ ] 6.3 Preparar la rama del PR: antes de empezar el grupo 1 la implementación se hace en la rama `feature/add-notify-message-consumer` (creada desde `main` del repositorio local/remoto del componente); aquí se commitean los últimos cambios y se sube la rama al remoto; verificar con `git status` limpio y `git log origin/feature/add-notify-message-consumer` mostrando los commits.
- [ ] 6.4 Revisión de PR antes de abrirlo: ejecutar `/code-review` sobre el diff de la rama (y opcionalmente `/security-review`), corregir los hallazgos confirmados y volver a pasar `./mvnw verify`; verificar que no quedan hallazgos abiertos o que los descartados están justificados en la descripción del PR.
- [ ] 6.5 Redactar la descripción del PR (resumen, cambios por capability, cómo probar, versión `0.1.0` y extracto del CHANGELOG) y dejarla lista para que el usuario abra el PR; verificar que enlaza a `openspec/changes/add-notify-message-consumer/`. Abrir el PR solo con confirmación explícita del usuario.

## Workflow follow-up

- Tras el merge, volver a `0.2.0-SNAPSHOT` (o la versión que toque) para el siguiente desarrollo.
- Archivar el cambio cuando se haya revisado y mergeado la implementación.
