## Why

Hoy cada notificación que publica `pet` solo se escribe en el log. Queremos que también se avise por email. Además, el procesamiento debe poder crecer con más acciones sin tocar el consumidor. Para ello cada mensaje se procesa como una saga: una secuencia ordenada de pasos (registrar en log, enviar email, …) que se confirma al broker solo cuando terminan todos.

## What Changes

- **Procesamiento por pasos.** Cada mensaje válido recorre una secuencia de pasos en orden y se confirma (ACK) cuando todos terminan bien.
  - Si un paso falla, no se ejecutan los siguientes y el mensaje se trata con la política de fallo actual: se reencola una vez y, si vuelve a fallar en la reentrega, se descarta.
  - El log registra el inicio, el resultado y la duración de cada paso, con el request id del mensaje.
- **Paso 1 – registro en log.** Es el comportamiento actual, convertido en un paso más.
- **Paso 2 – envío de email** (nuevo).
  - Por cada notificación se envía un email de texto a los destinatarios configurados.
  - El asunto lleva un prefijo configurable y la `description`; el cuerpo incluye `id`, `description` y `detail`.
  - El envío se hace por SMTP. Por defecto apunta a Gmail (`smtp.gmail.com:587` con STARTTLS y contraseña de aplicación).
- **Configuración del correo reemplazable.**
  - Servidor, puerto, usuario, contraseña, autenticación y STARTTLS se toman de variables de entorno (`MAIL_*`).
  - También el remitente, el nombre visible, los destinatarios y el prefijo del asunto (`NOTIFICATION_EMAIL_*`).
  - Así se puede cambiar a Mailpit, Outlook u otro SMTP sin tocar el código. Ninguna credencial va en el repositorio.
- **Email desactivable.** Con `NOTIFICATION_EMAIL_ENABLED=false` el paso de email no se ejecuta y el resto del procesamiento sigue igual.
- **Validación al arrancar.** Con el email activado, la aplicación no arranca si falta el remitente o los destinatarios, o si una dirección no es válida, y el error indica qué falta.
- **Entorno local y tests.** Se usa Mailpit, un SMTP local que muestra los correos en una web y no envía nada real. Los tests usan servidores SMTP de prueba y nunca envían correos reales.
- **Versión.** Pasa a `0.2.0` (MINOR: funcionalidad nueva compatible), con su entrada en el CHANGELOG.

## Capabilities

### New Capabilities
- `notification-processing`: procesamiento de cada notificación válida como una saga de pasos ordenados.
  - Orden de los pasos.
  - Confirmación solo al completar todos.
  - Qué ocurre cuando un paso falla.
  - Trazabilidad de cada paso en el log.
- `notification-email`: aviso por email de cada notificación.
  - Contenido del email.
  - Remitente y destinatarios.
  - Configuración reemplazable del servidor de correo.
  - Activación y desactivación.
  - Validación de la configuración al arrancar.
  - Tratamiento de los fallos de envío.

### Modified Capabilities
- `notification-message-consumption`: el requisito "Registro del mensaje en el log" pasa a ser el primer paso del procesamiento. El ACK manual se envía cuando terminan todos los pasos, no solo el registro en el log.

## Impact

- **Código:**
  - el `NotificationService` actual pasa a ser un orquestador de pasos;
  - el registro en log se convierte en un paso;
  - nuevo paso de email con un puerto de envío y un adaptador SMTP;
  - nuevas propiedades de configuración del email.
  - El consumidor de RabbitMQ no cambia.
- **Dependencias:** `spring-boot-starter-mail` y librerías de test SMTP: GreenMail en memoria, y Mailpit con Testcontainers para los IT.
- **Configuración:** variables `MAIL_*` y `NOTIFICATION_EMAIL_*`. El health indicator `mail` de Actuator queda desactivado por defecto: comprobar el SMTP de Gmail en cada consulta de health iniciaría sesión una y otra vez.
- **Sistemas externos:** una cuenta de Gmail con verificación en dos pasos y contraseña de aplicación, o cualquier otro SMTP. Mailpit en Docker para desarrollo.
- **Comportamiento visible:** cada notificación tarda más en confirmarse (lo que tarde el SMTP). Si el SMTP no está disponible, el mensaje se reencola una vez y luego se descarta (ver Notes del CHANGELOG 0.1.0: todavía no hay cola de mensajes fallidos).
