# Tasks

Se trabaja tarea por tarea: al terminar cada una se informa de qué cambió, cómo probarlo y se pide aprobación antes de hacer commit. La implementación se hace en la rama `feature/add-notification-saga-email`.

## 1. Dependencias y configuración base

- [x] 1.1 En `pom.xml`:
  - añadir `spring-boot-starter-mail`, y de test `com.icegreen:greenmail-junit5` (versión 2.x, compatible con Jakarta Mail, en la propiedad `greenmail.version`);
  - pasar la versión a `0.2.0-SNAPSHOT` si no lo está.
  - Verificar con `./mvnw -q dependency:resolve` sin errores y `./mvnw test` en verde.
- [x] 1.2 Añadir a `application.yaml` las propiedades de D6:
  - `spring.mail.*` con las variables `MAIL_*` y los timeouts;
  - `notification.email.*` con las variables `NOTIFICATION_EMAIL_*`;
  - `management.health.mail.enabled: ${MAIL_HEALTH_ENABLED:false}`.
  - Crear `src/test/resources/config/application.yaml` con `notification.email.enabled: false` (D8).
  - Verificar con `./mvnw test` en verde, sin que ningún test conecte con un SMTP, y con `GET /actuator/health` sin componente `mail`, que se comprueba en `ActuatorEndpointsTest`.

## 2. Saga de pasos (spec `notification-processing`)

- [x] 2.1 Crear `service.step.NotificationStep` y `LogNotificationStep` (`@Order(100)`), con el mismo log que `LoggingNotificationService`. Hasta la 2.2, `LoggingNotificationService` delega en el paso; en la 2.2 se elimina y lo sustituye la saga.
  - Mover su test a `LogNotificationStepTest`.
  - Verificar con `./mvnw test` que el log del mensaje no cambia; `ReactiveNotificationConsumerTest` sigue comprobando `Notificación recibida` y el ACK.
- [x] 2.2 Crear `service.NotificationSaga implements NotificationService` y `NotificationStepException` (D2). Verificar con tests unitarios de Mockito y StepVerifier:
  - los pasos se ejecutan en orden y el segundo no empieza hasta que termina el primero;
  - si un paso falla, los siguientes no se ejecutan y el error es `NotificationStepException` con el nombre del paso;
  - el log tiene una línea por paso con el resultado, la duración y el request id (`OutputCaptureExtension`);
  - sin pasos opcionales, solo se ejecuta el log.
- [x] 2.3 Verificar con test de contexto (sin broker, con el email desactivado) que el `NotificationService` inyectado en el consumidor es `NotificationSaga` y que solo contiene `LogNotificationStep`. Comprobar también que `./mvnw verify` sigue en verde, con los IT de consumo sin cambios.

## 3. Envío de email (spec `notification-email`)

- [x] 3.1 Crear `config.EmailProperties` y `config.EmailConfig`, con la validación al arrancar de D6. Verificar con `ApplicationContextRunner`:
  - con el email activado y sin `to`, el contexto falla nombrando `notification.email.to`;
  - con `to=no-es-un-email`, falla indicando que la dirección no es válida;
  - sin `from` ni `spring.mail.username`, falla nombrando el remitente;
  - con una configuración válida, arranca;
  - con el email desactivado y sin configuración, arranca;
  - el mensaje de error nunca contiene la contraseña.
- [x] 3.2 Crear `model.EmailMessage` y `mapper.NotificationEmailMapper` (D4). Verificar con un test unitario:
  - asunto `[Pet] Alta`;
  - cuerpo con `a1`, `Alta` y el `detail` indentado;
  - cabecera `X-Notification-Id: a1`;
  - remitente con nombre visible, y `from` vacío sustituido por `spring.mail.username`;
  - varios destinatarios.
- [x] 3.3 Crear `client.EmailSender` y `client.mail.SmtpEmailSender` (D3, envío en `boundedElastic`). Verificar con un test contra GreenMail en memoria (sin Docker):
  - llega un email con remitente, destinatarios, asunto, cuerpo UTF-8 con acentos y la cabecera `X-Notification-Id`;
  - con un servidor que rechaza la autenticación, el `Mono` termina con error.
- [x] 3.4 Crear `service.step.EmailNotificationStep` (`@Order(200)`, `@ConditionalOnBooleanProperty("notification.email.enabled")`) con los reintentos de D5. Verificar con tests unitarios (Mockito y `StepVerifier.withVirtualTime`):
  - si el primer intento falla y el segundo funciona, se envía una sola vez y el paso termina bien;
  - si fallan 3 intentos, el paso falla con un WARN por cada reintento y un error sin la contraseña;
  - el log indica a cuántos destinatarios se envió.
  - Con un test de contexto, comprobar que con el email activado la saga contiene log y email en ese orden, y con el email desactivado, solo log.
- [x] 3.5 Crear un IT de extremo a extremo, `NotificationEmailIT`: RabbitMQ y Mailpit con Testcontainers, con el email activado apuntando a Mailpit.
  - Un mensaje publicado como lo hace `pet` produce un email en Mailpit (se consulta su API `/api/v1/messages`) con el asunto y el cuerpo esperados, y la cola queda vacía.
  - Con Mailpit parado, el mensaje no se confirma (vuelve a la cola) y el log registra el fallo del paso `email`.
  - Verificar con `./mvnw verify -Dit.test=NotificationEmailIT`.
- [x] 3.6 Añadir a `[Unreleased]` del `CHANGELOG.md`:
  - la saga y el paso de email;
  - las variables `MAIL_*` y `NOTIFICATION_EMAIL_*`, con ejemplos para Gmail (contraseña de aplicación) y para Mailpit;
  - la validación al arrancar y `NOTIFICATION_EMAIL_ENABLED=false`;
  - y en Notes: el health `mail` desactivado, los posibles duplicados (D7) y el límite de Gmail.
  - Verificar la entrada.

## 4. Verificación integrada

- [x] 4.1 Ejecutar `./mvnw test`, que no necesita Docker, y `./mvnw verify` completo. Verificar que todos los tests pasan y que ninguno envía correo real (sin variables `MAIL_*` definidas en el entorno del build).
- [x] 4.2 Prueba manual con Mailpit: arrancar Mailpit (D9) y el servicio con `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_SMTP_AUTH=false`, `MAIL_STARTTLS=false` y `NOTIFICATION_EMAIL_TO=prueba@local`.
  - Enviar un `POST` a `pet` en `/api/v1/messages` y comprobar en http://localhost:8025 el email recibido.
  - En el log deben aparecer los pasos `log` y `email` y el ACK.
- [x] 4.3 Prueba manual con Gmail: con `MAIL_USERNAME`, `MAIL_PASSWORD` (contraseña de aplicación) y `NOTIFICATION_EMAIL_TO` definidos por el usuario, enviar un mensaje desde `pet` y que el usuario confirme que recibe el email en su buzón.

## 5. Versión, CHANGELOG y PR

- [x] 5.1 Pasar la versión a `0.2.0` en `pom.xml` y cerrar el CHANGELOG como `[0.2.0] - <fecha>`. Verificar con `./mvnw -q validate` y que `build-info` muestra `0.2.0`.
- [x] 5.2 Hacer la revisión con `/code-review` sobre el diff de la rama, corregir los hallazgos confirmados y volver a pasar `./mvnw verify`. Verificar que no quedan hallazgos abiertos.
- [ ] 5.3 Subir la rama y redactar la descripción del PR (resumen, cambios por capability, cómo probar con Mailpit y Gmail, versión `0.2.0`). Verificar que enlaza a `openspec/changes/add-notification-saga-email/`. El PR se abre solo con confirmación explícita del usuario.

## Workflow follow-up

- Tras el merge: archivar el cambio (sincronizar las specs) y pasar a `0.3.0-SNAPSHOT`.
