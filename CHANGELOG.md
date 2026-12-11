# Changelog

Todos los cambios relevantes de `notification-consumer` se documentan en este fichero.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el
proyecto usa [Semantic Versioning 2.0.0](https://semver.org/lang/es/).

## Política de versionado

La versión está en `pom.xml` (`MAJOR.MINOR.PATCH`, con `-SNAPSHOT` mientras está en
desarrollo) y el build falla si no cumple el formato. Cada cambio entregado la
incrementa según su impacto:

- **MAJOR**: rompe la compatibilidad de la API REST o del formato de mensaje que se acepta.
- **MINOR**: añade funcionalidad compatible.
- **PATCH**: solo corrige errores, sin cambiar la funcionalidad.

Mientras la versión sea `0.x` la API no se considera estable.

Al entregar una versión, la sección `[Unreleased]` pasa a `[X.Y.Z] - AAAA-MM-DD`
y el `pom.xml` se fija a `X.Y.Z` (sin `-SNAPSHOT`).

## [Unreleased]

## [0.2.0] - 2026-12-11

### Added

- Procesamiento de cada notificación como una saga de pasos que se ejecutan en orden,
  uno detrás de otro. El mensaje solo se confirma (ACK) cuando terminan todos.
  - Pasos: `log` (el registro en el log que ya existía) y `email` (nuevo).
  - Si un paso falla, no se ejecutan los siguientes y se aplica la misma política que
    antes: el mensaje se reencola una vez y, si vuelve a fallar en la reentrega, se
    descarta.
  - Cada paso deja una línea en el log con su resultado y su duración, con el request id
    del mensaje: `Paso email de la notificación a1 completado en 812 ms`.
  - Al arrancar, el log indica los pasos activos:
    `Procesamiento de notificaciones con los pasos: [log, email]`.
- Paso `email`: envía un email de texto por cada notificación a los destinatarios
  configurados, por SMTP (Gmail por defecto).
  - Asunto: prefijo y `description` (`[RB-DC] Alta`). Cuerpo: `id`, `description` y
    `detail` como JSON indentado. Cabecera `X-Notification-Id` con el `id`.
  - Un único email con todos los destinatarios. El log indica a cuántos se envió, no
    sus direcciones.
  - Si el envío falla, se reintenta hasta 2 veces con espera creciente (1 s, máximo
    5 s); después el paso falla. Cada intento termina en 15 s como máximo, y cada
    operación con el servidor SMTP en 5 s.
  - La cabecera `X-Notification-Id` solo se añade si el `id` es un identificador seguro
    (1 a 64 caracteres de `[A-Za-z0-9._-]`); el log de los pasos muestra `(id no válido)`
    en lugar de un `id` que no lo es.
  - Configuración por variables de entorno (las credenciales nunca van en el repositorio):

    | Variable | Por defecto | Uso |
    |---|---|---|
    | `NOTIFICATION_EMAIL_ENABLED` | `true` | `false` desactiva el paso (no exige ni usa configuración de correo) |
    | `NOTIFICATION_EMAIL_TO` | | Destinatarios, separados por comas (obligatorio) |
    | `NOTIFICATION_EMAIL_FROM` | `MAIL_USERNAME` | Dirección del remitente (admite `Nombre <dirección>`) |
    | `NOTIFICATION_EMAIL_FROM_NAME` | `Notificaciones RB-DC` | Nombre visible del remitente |
    | `NOTIFICATION_EMAIL_SUBJECT_PREFIX` | `[RB-DC]` | Texto delante de la descripción en el asunto |
    | `MAIL_HOST` / `MAIL_PORT` | `smtp.gmail.com` / `587` | Servidor SMTP |
    | `MAIL_USERNAME` / `MAIL_PASSWORD` | | Cuenta SMTP |
    | `MAIL_SMTP_AUTH` / `MAIL_STARTTLS` | `true` / `true` | Autenticación y STARTTLS (obligatorio: sin él no se envía) |
    | `MAIL_TIMEOUT_MS` | `5000` | Timeouts de conexión, lectura y escritura |
    | `MAIL_HEALTH_ENABLED` | `false` | Componente `mail` en `/actuator/health` |

  - Gmail: `MAIL_USERNAME` es la dirección completa y `MAIL_PASSWORD` una contraseña de
    aplicación (requiere la verificación en dos pasos;
    https://myaccount.google.com/apppasswords), no la contraseña de la cuenta.
  - Servidor de pruebas local, sin enviar correos reales: Mailpit
    (`docker run -d --name mailpit -p 1025:1025 -p 8025:8025 axllent/mailpit`) con
    `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_SMTP_AUTH=false` y `MAIL_STARTTLS=false`;
    los correos se ven en http://localhost:8025.
  - Validación al arrancar: con el email activado, la aplicación no arranca si no hay
    destinatarios, si no hay remitente (`NOTIFICATION_EMAIL_FROM` ni `MAIL_USERNAME`) o
    si alguna dirección no es válida. El error nombra la propiedad y la variable que hay
    que corregir, nunca la contraseña.

### Changed

- **Configuración obligatoria al actualizar:** el email está activado por defecto, así
  que hay que definir `NOTIFICATION_EMAIL_TO` y la cuenta SMTP (`MAIL_USERNAME`,
  `MAIL_PASSWORD`), o `NOTIFICATION_EMAIL_ENABLED=false` para mantener el
  comportamiento de 0.1.0.
- La línea `Notificación recibida …` del log la escribe ahora
  `c.d.n.s.s.LogNotificationStep` (antes `c.d.n.s.LoggingNotificationService`).

### Notes

- El componente `mail` de `/actuator/health` está desactivado por defecto: con Gmail,
  cada consulta abriría una sesión SMTP autenticada, y un servidor de correo caído
  pondría el servicio en `DOWN` aunque siga consumiendo.
- Posibles emails duplicados: si el email se envía pero el ACK no llega al broker
  (caída de la conexión o de la aplicación entre ambos), el mensaje se vuelve a
  procesar. La cabecera `X-Notification-Id` permite detectarlos.
- Si el envío falla en todos los intentos y también en la reentrega, la notificación
  se descarta sin email (sigue sin haber DLX).
- Gmail limita los envíos (unos 500 al día en una cuenta personal). Para más volumen,
  basta con apuntar las variables `MAIL_*` a otro proveedor SMTP.

## [0.1.0] - 2026-12-11

Primera versión.

### Added

- Consumidor de la cola `notify.messages` (exchange `notify.exchange`, routing key
  `notify.message`), los mensajes que publica `pet`, con Reactor RabbitMQ.
  - Declara la topología con la misma definición que `pet` (exchange direct durable,
    cola durable sin argumentos y binding), así que puede arrancar antes o después de `pet`.
  - Cada mensaje (`{id, description, detail}` en JSON) se registra en el log (INFO) y,
    después, se confirma al broker con ACK manual, que también queda en el log. Los
    mensajes se procesan de uno en uno con un prefetch de 10.
  - El message-id del mensaje es el request id de sus líneas de log (o un UUID si falta).
  - Un mensaje con cuerpo inválido se registra como error (cuerpo truncado a 500
    caracteres) y se descarta sin reencolar. Un fallo al procesarlo lo devuelve a la cola
    una vez; si vuelve a fallar en la reentrega, se descarta. En ningún caso se detiene
    el consumo.
  - Arranca aunque RabbitMQ no esté disponible y reintenta la conexión con espera
    creciente de 1 s hasta 30 s, sin límite de intentos; también se reconecta si el
    broker cierra el consumo (por ejemplo, al borrar la cola).
  - Usa la misma conexión configurada que Spring (`spring.rabbitmq.*`, incluido SSL y
    varias direcciones).
- `GET /api/v1/stats`: estadísticas de consumo que el broker mantiene para el exchange
  (`notify.exchange`) y la cola (`notify.messages`) configurados, obtenidas en cada
  llamada de la API HTTP de RabbitMQ Management.
  - `exchange`: `name`, `type`, `publishedIn`, `publishedOut`, `publishInRate`, `publishOutRate`.
  - `queue`: `name`, `messages`, `messagesReady`, `messagesUnacknowledged`, `consumers`,
    `delivered`, `acknowledged`, `redelivered`, `deliverRate`, `ackRate`.
  - `collectedAt`: instante (UTC) de la consulta.
  - Errores en `application/problem+json`: 404 si el exchange o la cola no existen y 503
    si la API de management no responde, no es accesible o rechaza las credenciales.
  - Configuración: `notification.management.url` (`RABBITMQ_MANAGEMENT_URL`, por defecto
    `http://localhost:15672`) y las credenciales de AMQP; timeouts de 5 s.
- Documentación OpenAPI 3 de la API REST (springdoc): `GET /v3/api-docs`, con la versión
  del componente, y Swagger UI en `/swagger-ui.html`. Describe `GET /api/v1/stats` con
  sus respuestas 200, 404 y 503 y la cabecera opcional `X-Request-Id`.
- Spring Boot Actuator, con solo dos endpoints expuestos por HTTP:
  - `GET /actuator/health`: estado global y de cada componente, incluido RabbitMQ
    (`rabbit`), sin detalles internos. Responde 503 si algún componente está `DOWN`.
  - `GET /actuator/info`: versión del componente (`build.version`, la del `pom.xml`,
    con artefacto, nombre, grupo y fecha de build), versión de Java (`java.version`)
    y sistema operativo (`os`).
- Validación de la versión en el build: `maven-enforcer-plugin` falla si la versión
  del `pom.xml` no cumple Semantic Versioning.
- Microservicio reactivo sobre Spring WebFlux (Netty), en el puerto 8081 por defecto
  (`SERVER_PORT`).
- Log con Log4j2, con el mismo patrón legible en consola y en archivo:
  fecha con zona, nivel, `[hilo]`, `[requestId]`, `clase:línea` y mensaje (con los
  saltos de línea escapados, para que no se puedan falsificar líneas).
  - Archivo `logs/notification-consumer.log` (`LOG_PATH`), que rota cada día o a
    los 10 MB y conserva 7 archivos comprimidos.
  - Request id por petición HTTP: se toma la cabecera `X-Request-Id` si es válida
    (1 a 64 caracteres de `[A-Za-z0-9._-]`) o se genera un UUID, se devuelve en la
    respuesta y aparece en todo el log de la petición aunque cambie de hilo.

### Notes

- Los mensajes inválidos se pierden: no hay cola de mensajes fallidos (DLX) todavía.
- `GET /api/v1/stats` necesita el plugin `rabbitmq_management` en el broker y un usuario
  con tag `monitoring` o `administrator`. Los contadores son del broker: incluyen a todos
  los productores y consumidores y se reinician cuando el broker se reinicia.
