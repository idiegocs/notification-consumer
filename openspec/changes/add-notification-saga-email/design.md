## Context

- **Consumidor actual** (`messaging.rabbit.ReactiveNotificationConsumer`): convierte cada mensaje y llama a `service.NotificationService.handle(NotificationMessage)`.
  - Cuando el `Mono` termina, envía el ACK.
  - Si falla, reencola el mensaje una vez y lo descarta si vuelve a fallar en la reentrega (D4 de `add-notify-message-consumer`).
  - Procesa los mensajes de uno en uno, con un prefetch de 10.
- **Única implementación hoy:** `service.LoggingNotificationService`, que escribe el mensaje en el log.
- **Estructura por capas** (D14 del cambio anterior): `config`, `service`, `client` para los puertos hacia sistemas externos (con un subpaquete por adaptador), `mapper`, `model`.
- **Stack reactivo:** WebFlux y Reactor. El envío SMTP de Spring (`JavaMailSender`) es bloqueante.
- **Tests:** los unitarios no usan Docker ni conectan con sistemas reales. Los IT (`*IT`) usan Testcontainers.

Motivación y alcance: ver `proposal.md`. Requisitos: ver `specs/`.

## Goals / Non-Goals

**Goals:**
- Que añadir un paso nuevo al procesamiento sea crear una clase, sin tocar el consumidor ni el orquestador.
- Que el envío de email no bloquee los hilos de Reactor.
- Configuración de correo 100 % por variables de entorno, sin credenciales en el repositorio, y tests que nunca envíen correos reales.

**Non-Goals:**
- Guardar el estado de la saga (qué pasos se completaron) para no repetirlos en una reentrega.
- Compensaciones: un email enviado no se puede deshacer.
- Plantillas HTML, adjuntos o destinatarios por mensaje (por ejemplo, `detail.email`).
- API HTTP de proveedores (SendGrid, SES…), seguimiento de entrega y rebotes.
- Cola de mensajes fallidos (DLX).

## Decisions

### D1. Saga orquestada en memoria
`NotificationSaga` recorre una lista ordenada de pasos para cada mensaje y termina cuando acaban todos.

**Alternativas descartadas:**
- **Estado persistido por paso (MySQL o Redis):** evita repetir pasos en una reentrega, pero añade una tabla, migraciones y limpieza, y hoy solo protegería frente a emails duplicados en casos raros (D7).
- **Coreografía con una cola por paso:** más topología y una DLX por paso.
- **Frameworks de sagas (Temporal, Camunda, Axon):** demasiada infraestructura para dos pasos.

La interfaz de pasos permite pasar más adelante a estado persistido sin cambiar los pasos.

### D2. Modelo de pasos
- **Paso:** `service.step.NotificationStep` con dos métodos, `String name()` y `Mono<Void> execute(NotificationMessage)`.
- **Orden:** cada implementación es un `@Component` con `@Order`:
  - `LogNotificationStep` (orden 100), que sustituye a `LoggingNotificationService` con el mismo mensaje de log;
  - `EmailNotificationStep` (orden 200), creado solo si `notification.email.enabled=true`, con `@ConditionalOnBooleanProperty`.
- **Orquestador:** `service.NotificationSaga` implementa `NotificationService`, que sigue siendo el único punto de entrada del consumidor. Recibe la `List<NotificationStep>` ordenada por Spring y ejecuta los pasos con `Flux.fromIterable(steps).concatMap(...)`, de modo que cada paso empieza cuando el anterior ha terminado.
- **Log por paso:** una línea al terminar cada paso, en INFO si va bien (`Paso log de la notificación a1 completado en 3 ms`) o en ERROR con la causa si falla; no se registra el inicio para no duplicar líneas.
- **Fallo:** el error se envuelve en `NotificationStepException(stepName, cause)`, así el log del consumidor identifica el paso.
- **Consumidor:** no cambia. Su política de reencolar una vez y descartar en la reentrega cumple el requisito "Fallo de un paso".
- **Por qué no una cadena de handlers ni eventos de Spring:** la lista explícita hace visibles el orden y el corte en el primer fallo, y se prueba con mocks sin contexto.

### D3. Puerto de envío y adaptador SMTP
- **Puerto:** `client.EmailSender`, con `Mono<Void> send(EmailMessage)`.
- **Modelo:** `model.EmailMessage(from, fromName, List<String> to, subject, body, Map<String,String> headers)`.
- **Adaptador:** `client.mail.SmtpEmailSender` usa el `JavaMailSender` autoconfigurado (`spring-boot-starter-mail`).
  - Construye un `MimeMessage` de texto plano en UTF-8 con `MimeMessageHelper`.
  - Como el envío es bloqueante, se ejecuta con `Mono.fromRunnable(...).subscribeOn(Schedulers.boundedElastic())`.
  - Los errores (`MailException`) se propagan tal cual.
- **Por qué SMTP y no la API HTTP de un proveedor:** el mismo código vale para Gmail, Mailpit, Outlook o SES por SMTP, y no hace falta dar de alta una cuenta en un proveedor. Un adaptador HTTP con `WebClient` se puede añadir después implementando el mismo puerto.

### D4. Contenido del email (`mapper.NotificationEmailMapper`)
- **Asunto:** `<subjectPrefix> <description>`, por ejemplo `[RB-DC] Alta` con el prefijo por defecto.
- **Cuerpo de texto:** `ID`, `Descripción` y `Detalle`, con el `detail` en JSON indentado (`JsonMapper` con `INDENT_OUTPUT`).
- **Cabecera** `X-Notification-Id: <id>`, para que quien reciba los correos pueda filtrarlos o detectar duplicados (D7). Solo si el id es seguro (1 a 64 caracteres de `[A-Za-z0-9._-]`), como el request id: el id llega sin validar y uno con saltos de línea añadiría cabeceras. Por la misma razón, el log de los pasos y `NotificationStepException` usan ese id seguro o `(id no válido)`.
- **Remitente** `fromName <from>`. `from` es `notification.email.from` o, si está vacío, `spring.mail.username`.

### D5. Reintentos del paso de email
- **Reintento:** `EmailNotificationStep` aplica `retryWhen(Retry.backoff(2, 1s).maxBackoff(5s))` al `send`, lo que da 3 intentos como máximo y un WARN por cada reintento.
- **Timeouts:** cada intento completo está limitado a 15 s (`timeout` de Reactor), y dentro de él cada operación con el servidor por los timeouts SMTP de Jakarta Mail (`mail.smtp.connectiontimeout`, `timeout` y `writetimeout`, de 5 s por defecto).
- **Tras el último intento** el paso falla y se aplica D2.
- **Por qué dentro del paso:** sin estos reintentos, un corte breve del SMTP consumiría los dos únicos intentos del mensaje (reencolado y reentrega) y la notificación se perdería.
- **Por qué solo 2 reintentos:** los mensajes se procesan de uno en uno, así que el peor caso, unos 48 s (3 × 15 s más esperas), retrasa los mensajes que vienen detrás.

### D6. Configuración
```yaml
spring:
  mail:
    host: ${MAIL_HOST:smtp.gmail.com}
    port: ${MAIL_PORT:587}
    username: ${MAIL_USERNAME:}
    password: ${MAIL_PASSWORD:}
    properties:
      "[mail.smtp.auth]": ${MAIL_SMTP_AUTH:true}
      "[mail.smtp.starttls.enable]": ${MAIL_STARTTLS:true}
      "[mail.smtp.starttls.required]": ${MAIL_STARTTLS:true}
      "[mail.smtp.connectiontimeout]": ${MAIL_TIMEOUT_MS:5000}
      "[mail.smtp.timeout]": ${MAIL_TIMEOUT_MS:5000}
      "[mail.smtp.writetimeout]": ${MAIL_TIMEOUT_MS:5000}
notification:
  email:
    enabled: ${NOTIFICATION_EMAIL_ENABLED:true}
    from: ${NOTIFICATION_EMAIL_FROM:}
    from-name: ${NOTIFICATION_EMAIL_FROM_NAME:Notificaciones RB-DC}
    to: ${NOTIFICATION_EMAIL_TO:}
    subject-prefix: ${NOTIFICATION_EMAIL_SUBJECT_PREFIX:[RB-DC]}
management:
  health:
    mail:
      enabled: ${MAIL_HEALTH_ENABLED:false}
```
- **Propiedades:** `config.EmailProperties` es un record `@ConfigurationProperties("notification.email")`. `to` se enlaza como `List<String>`, así que acepta una lista separada por comas.
- **Validación al arrancar** (`config.EmailConfig`, solo con el email activado):
  - hay al menos un destinatario;
  - hay remitente efectivo (`from` o `spring.mail.username`);
  - todas las direcciones pasan `InternetAddress.validate()`.
  - Si algo falla, lanza una excepción que nombra la propiedad (`notification.email.to`…) y nunca la contraseña. Se usa `InternetAddress` y no `@Email` de Bean Validation porque es más estricta y es la que usará el envío.
- **Health `mail` desactivado por defecto:** con Gmail, cada consulta de `/actuator/health` abriría una sesión SMTP autenticada. Además, un SMTP caído pondría el servicio en DOWN aunque siga consumiendo.

### D7. Entrega "al menos una vez" y duplicados
El email es el último paso, así que una reentrega por fallo del email no ha enviado nada todavía. Solo puede haber un email duplicado si el email se envía y luego se pierde el ACK (caída de la conexión o de la aplicación entre el envío y el ACK). Se acepta en esta versión. La cabecera `X-Notification-Id` permite detectarlo. Para "como mucho una vez" haría falta el estado persistido de D1.

### D8. Tests
- **Unitarios** (Mockito, sin Docker):
  - `NotificationSaga`: orden, corte en el primer fallo, log por paso con el request id y paso desactivado;
  - `EmailNotificationStep`: reintentos con `StepVerifier.withVirtualTime`;
  - `NotificationEmailMapper`: contenido del email;
  - validación de `EmailConfig` con `ApplicationContextRunner`.
- **`SmtpEmailSender` contra GreenMail en memoria** (`com.icegreen:greenmail-junit5`, versión 2.x para Jakarta Mail). Es un test unitario sin Docker; comprueba remitente, destinatarios, asunto, cuerpo UTF-8 y cabecera.
- **IT de extremo a extremo:** Mailpit con Testcontainers (`GenericContainer("axllent/mailpit")`, SMTP en el puerto 1025 y API en el 8025). Un mensaje publicado como lo hace `pet` produce un email en Mailpit (se consulta su API `/api/v1/messages` con `WebClient`) y se confirma. Con Mailpit parado, el mensaje no se confirma.
- **Contextos que no prueban el email:** se añade `src/test/resources/config/application.yaml` con `notification.email.enabled: false`. Spring lo carga además del `application.yaml` principal y con más prioridad, y los tests de email lo activan explícitamente. Así ningún test intenta conectar con Gmail.

### D9. Entorno local
- **Mailpit:** `docker run -d --name mailpit -p 1025:1025 -p 8025:8025 axllent/mailpit`, con `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_SMTP_AUTH=false` y `MAIL_STARTTLS=false`.
- **Gmail:** `MAIL_USERNAME` y `MAIL_PASSWORD` (contraseña de aplicación) más `NOTIFICATION_EMAIL_TO`.
- Ambos casos se documentan en el CHANGELOG.

## Risks / Trade-offs

- **[El SMTP lento retiene la cola]** Un mensaje puede tardar hasta unos 48 s si el SMTP no responde o responde muy lento, y los siguientes esperan. → Timeouts de 5 s por operación y 15 s por intento, y solo 2 reintentos (D5). Paralelizar el consumo queda fuera de este cambio.
- **[Límites de Gmail]** Unos 500 correos al día; Google puede bloquear envíos masivos. → Volumen bajo esperado. Para más volumen, cambiar las variables `MAIL_*` a SES o SendGrid por SMTP sin tocar el código.
- **[Notificaciones perdidas]** Si el email falla en los 3 intentos y otra vez en la reentrega, el mensaje se descarta y no queda registro duradero. → Error en el log con el id; la DLX queda pendiente (ya anotado en 0.1.0).
- **[Emails duplicados]** Ver D7. → Cabecera `X-Notification-Id`.
- **[La aplicación no arranca sin configurar el email]** Con el valor por defecto `enabled=true`, falta `NOTIFICATION_EMAIL_TO` en entornos existentes. → El error dice exactamente qué falta; `NOTIFICATION_EMAIL_ENABLED=false` restaura el comportamiento anterior.
- **[Datos de la notificación en el email]** El `detail` sale por correo a los destinatarios. → Destinatarios controlados por configuración; si el `detail` contuviera datos sensibles, habría que filtrarlo (fuera de alcance).
- **[Credenciales filtradas]** → Solo por variables de entorno. La contraseña de aplicación se puede revocar sin cambiar la contraseña de Google y nunca se escribe en el log.

## Migration Plan

1. Antes de desplegar `0.2.0`, definir `MAIL_USERNAME`, `MAIL_PASSWORD` y `NOTIFICATION_EMAIL_TO` (y opcionalmente `NOTIFICATION_EMAIL_FROM_NAME`), o bien `NOTIFICATION_EMAIL_ENABLED=false`.
2. **Rollback sin redesplegar:** `NOTIFICATION_EMAIL_ENABLED=false` deja solo el paso de log. Volver a `0.1.0` también funciona: el formato del mensaje y la topología no cambian.
