# notification-email Specification

## Purpose

Aviso por email de cada notificación recibida: qué se envía y a quién, cómo se configura el servidor de correo sin cambiar el código ni guardar credenciales en el repositorio, y qué ocurre cuando el envío falla o la configuración es incorrecta.

## Requirements

### Requirement: Email por notificación
Por cada notificación procesada con el email activado, el sistema SHALL enviar un único email de texto a todos los destinatarios configurados. El asunto SHALL ser el prefijo configurado seguido de la `description`. El cuerpo SHALL incluir el `id`, la `description` y el `detail` como JSON legible.

#### Scenario: Contenido del email
- **WHEN** se procesa la notificación `{"id":"a1","description":"Alta","detail":{"petId":7}}` con prefijo de asunto `[Pet]` y destinatario `equipo@example.com`
- **THEN** `equipo@example.com` recibe un email con asunto `[Pet] Alta`
- **AND** el cuerpo del email contiene `a1`, `Alta` y el `detail` con `petId` = 7

#### Scenario: Varios destinatarios
- **WHEN** los destinatarios configurados son `a@example.com,b@example.com` y se procesa una notificación
- **THEN** se envía un único email dirigido a `a@example.com` y a `b@example.com`

### Requirement: Remitente configurable
El email SHALL enviarse desde la dirección de remitente configurada, con el nombre visible configurado (por defecto `Notificaciones RB-DC`). Si no se configura un remitente, SHALL usarse el usuario del servidor de correo.

#### Scenario: Remitente con nombre visible
- **WHEN** el remitente es `micuenta@gmail.com` con nombre visible `Notificaciones RB-DC` y se envía un email
- **THEN** el email llega con remitente `Notificaciones RB-DC <micuenta@gmail.com>`

### Requirement: Servidor de correo configurable
El servidor, puerto, usuario, contraseña, autenticación y STARTTLS SHALL tomarse de variables de entorno, con Gmail por SMTP con STARTTLS como valor por defecto. El repositorio MUST NOT contener credenciales.

#### Scenario: Gmail por defecto
- **WHEN** solo se configuran el usuario y la contraseña de aplicación de Gmail por variables de entorno
- **THEN** el sistema envía los emails a través de `smtp.gmail.com` en el puerto 587 con STARTTLS y autenticación

#### Scenario: Otro servidor SMTP
- **WHEN** las variables de entorno apuntan a un servidor SMTP local en el puerto 1025, sin autenticación ni STARTTLS
- **THEN** el sistema envía los emails a ese servidor sin cambiar el código

### Requirement: Email desactivable
El envío de email SHALL poder desactivarse por configuración. Con el email desactivado, el sistema MUST NOT exigir configuración de correo y MUST NOT conectarse a ningún servidor de correo.

#### Scenario: Email desactivado
- **WHEN** el sistema arranca con el email desactivado y sin configuración de correo
- **THEN** la aplicación arranca, procesa las notificaciones y no envía ningún email

### Requirement: Validación de la configuración al arrancar
Con el email activado, el sistema MUST NOT arrancar si falta el remitente (y tampoco hay usuario del servidor), si no hay ningún destinatario o si alguna dirección no es válida. El error SHALL indicar qué propiedad falla, sin mostrar la contraseña.

#### Scenario: Faltan destinatarios
- **WHEN** el sistema arranca con el email activado y sin destinatarios configurados
- **THEN** la aplicación no arranca y el error indica que faltan los destinatarios

#### Scenario: Dirección inválida
- **WHEN** el sistema arranca con el destinatario `no-es-un-email`
- **THEN** la aplicación no arranca y el error indica que la dirección no es válida

### Requirement: Fallo de envío
Si el servidor de correo no responde o rechaza el envío, el sistema SHALL reintentar el envío hasta 2 veces más con una espera creciente. Si sigue fallando, el paso de email SHALL fallar y el mensaje SHALL tratarse según el procesamiento de la notificación. Cada operación con el servidor MUST esperar como mucho el timeout configurado (por defecto 5 s) y cada intento completo MUST terminar en 15 s como máximo.

#### Scenario: Fallo temporal del servidor
- **WHEN** el primer intento de envío falla y el segundo funciona
- **THEN** se envía un único email y la notificación se confirma con normalidad

#### Scenario: Servidor de correo caído
- **WHEN** el servidor de correo no está disponible en ninguno de los 3 intentos
- **THEN** el paso de email falla y el log contiene una entrada de error con la causa, sin la contraseña
- **AND** el mensaje no se confirma
