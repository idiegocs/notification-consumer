# Proposal

## Why

La aplicación `pet` publica mensajes `{id, description, detail}` en el exchange `notify.exchange` (direct, routing key `notify.message`), que terminan en la cola durable `notify.messages`, pero nadie los consume: se acumulan en el broker. `notification-consumer` es hoy un esqueleto de Spring Boot sin mensajería; este cambio le da un primer consumidor que lee esos mensajes y los registra en el log, como base para procesarlos más adelante.

## What Changes

- Construir el microservicio como **reactivo**: Spring WebFlux (Netty) para HTTP y Reactor RabbitMQ para consumir, sin bloquear hilos.
- Añadir las dependencias de RabbitMQ (`reactor-rabbitmq`, más `spring-boot-starter-rabbitmq` para configuración, topología y health) y Jackson para leer JSON.
- Configurar la conexión al broker local (`localhost:5672`, usuario/contraseña por `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD`, por defecto `guest`, `connection-timeout: 5s`), igual que el productor.
- Añadir propiedades `notification.messaging.*` (exchange, cola, routing key) con los valores del productor: `notify.exchange`, `notify.messages`, `notify.message`.
- Declarar de forma idempotente la misma topología que el productor (exchange direct durable, cola durable y binding), para que el consumidor pueda arrancar antes que `pet`.
- Añadir un consumidor reactivo que lee de `notify.messages` con confirmación manual, convierte el cuerpo JSON en un mensaje `{id, description, detail}` y delega en un servicio que lo escribe en el log (nivel INFO) con su `id`, `description` y `detail`.
- Los mensajes que no son JSON válido se registran como error y se descartan sin reencolar (no hay cola de mensajes muertos en este cambio).
- Si RabbitMQ no está disponible al arrancar o se pierde la conexión, la aplicación sigue en marcha y el consumidor reintenta la conexión con espera creciente.
- Añadir un servicio REST `GET /api/v1/stats` que devuelve las estadísticas de consumo que lleva el propio broker para el exchange y la cola configurados (mensajes publicados y enrutados en el exchange; mensajes en cola, listos, sin confirmar, consumidores, entregados, confirmados, reentregados y sus tasas). Los datos se piden en cada llamada a la API HTTP de RabbitMQ Management (`http://localhost:15672` por defecto, mismas credenciales que AMQP). La aplicación no guarda contadores propios: los valores son los del broker, que se reinician cuando el broker se reinicia.
- Si la API de management no responde o rechaza las credenciales, el servicio responde 503; si el exchange o la cola no existen, 404.
- Documentar la API REST con OpenAPI (springdoc, como `pet`): `/v3/api-docs` y Swagger UI en `/swagger-ui.html`.
- Añadir Spring Boot Actuator exponiendo por HTTP solo `health` (con el estado de cada componente, incluido RabbitMQ, sin detalles internos) e `info` (datos de Java, del sistema operativo y del build: nombre, artefacto, versión y fecha), con la misma configuración que `pet` más la información de build.
- Configurar el log con Log4j2: mismo patrón legible en consola y en archivo rotado, con hilo, request id, clase y línea. El request id sale de la cabecera `X-Request-Id` (o se genera) en HTTP y del `message-id` en los mensajes consumidos.
- Adoptar Semantic Versioning para la versión del componente (`pom.xml`): el build valida el formato y cada cambio entregado incrementa MAJOR/MINOR/PATCH según su impacto. Este cambio, primera funcionalidad, pasa de `0.0.1-SNAPSHOT` a `0.1.0-SNAPSHOT` (y se entrega como `0.1.0`).

Fuera de alcance: procesamiento real de la notificación (envío por email, etc.), deduplicación por `id`, dead-letter queue, reintentos configurados, contadores propios de la aplicación, histórico de estadísticas y seguridad del endpoint REST.

## Capabilities

### New Capabilities
- `notification-message-consumption`: recepción de los mensajes de notificación publicados en RabbitMQ: de qué cola se leen, qué formato se espera, qué se hace con cada mensaje (por ahora, registrarlo en el log) y cómo se tratan los mensajes inválidos y la indisponibilidad del broker.

- `broker-consumption-stats`: consulta por REST de las estadísticas que el broker mantiene para el exchange y la cola de notificaciones: qué datos se devuelven, de dónde salen, cómo se responde cuando el broker o los recursos no están disponibles y su documentación OpenAPI.

- `service-monitoring`: endpoints operativos del servicio (salud e información, incluida la versión del componente), la política de versionado semántico de esa versión y el formato del log con request id.

### Modified Capabilities
<!-- Ninguna: no existen specs previas. -->

## Impact

- `pom.xml`: nuevas dependencias `spring-boot-starter-rabbitmq`, `spring-boot-starter-webflux` (trae Jackson y Netty), `spring-boot-starter-webclient`, `reactor-rabbitmq` 1.5.6, `spring-boot-starter-actuator`, `spring-boot-starter-validation` y, para tests, `spring-boot-starter-rabbitmq-test`, `spring-boot-starter-webflux-test`, `reactor-test` + Testcontainers RabbitMQ (imagen `rabbitmq:4-management`).
- `pom.xml`: Log4j2 (`spring-boot-starter-log4j2`, excluyendo `spring-boot-starter-logging`) e `io.micrometer:context-propagation`; nuevo `src/main/resources/log4j2-spring.xml`; los archivos de log van a `logs/`.
- `src/main/resources/application.yaml`: configuración `spring.rabbitmq.*`, `notification.messaging.*`, `notification.management.*` (URL y credenciales de la API de management), `spring.http.clients.*` (timeouts) y `management.*` (Actuator).
- La aplicación pasa de ser solo un proceso a exponer HTTP (puerto 8080 por defecto).
- Nuevo código en `com.dc.notification_consumer.messaging` (propiedades, topología, consumidor reactivo, modelo del mensaje), un servicio que registra el mensaje y el servicio REST por capas como en `pet` (`controller`, `service`, `dto`, `exception` y `management` con el cliente de la API de management).
- Depende de que el broker tenga activo el plugin `rabbitmq_management`; el contenedor local (`rabbitmq:4-management`) lo tiene en el puerto 15672.
- Sistemas: comparte la cola `notify.messages` con el productor `pet`; la definición de la cola y el exchange debe coincidir exactamente con la de `pet` (durables, sin argumentos), o el broker rechaza la declaración (406).
- `pom.xml`: versión `0.1.0-SNAPSHOT`, goal `build-info` del `spring-boot-maven-plugin` y validación del formato SemVer con `maven-enforcer-plugin`.
- Los tests de integración necesitan Docker (Testcontainers).
