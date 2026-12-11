# notification-message-consumption Specification

## Purpose

Recepción de los mensajes de notificación que `pet` publica en RabbitMQ: de qué cola se leen, qué formato se espera, qué se hace con cada mensaje (por ahora, registrarlo en el log y confirmarlo con ACK manual) y cómo se tratan los mensajes inválidos y la indisponibilidad del broker.

## Requirements

### Requirement: Consumo de la cola de notificaciones
El sistema SHALL consumir los mensajes de la cola configurada (por defecto `notify.messages`), enlazada al exchange direct configurado (por defecto `notify.exchange`) con la routing key configurada (por defecto `notify.message`). Exchange, cola y routing key MUST ser configurables sin cambiar el código.

#### Scenario: Mensaje publicado por el productor
- **WHEN** el productor publica un mensaje en `notify.exchange` con routing key `notify.message`
- **THEN** el sistema recibe el mensaje desde la cola `notify.messages`
- **AND** el mensaje deja de estar en la cola una vez procesado

#### Scenario: Destino configurado por propiedades
- **WHEN** se arranca el sistema con otra cola, exchange y routing key configurados
- **THEN** el sistema consume de la cola configurada en lugar de la de por defecto

### Requirement: Topología compatible con el productor
Al conectar con el broker, el sistema SHALL asegurar que existen el exchange (direct, durable), la cola (durable, sin argumentos adicionales) y el binding con la routing key, creándolos si faltan y reutilizándolos si ya existen con la misma definición.

#### Scenario: El consumidor arranca antes que el productor
- **WHEN** el sistema arranca y ni el exchange ni la cola existen en el broker
- **THEN** el exchange, la cola y el binding quedan creados
- **AND** los mensajes que el productor publique después llegan a la cola y el sistema los consume

#### Scenario: La topología ya existe
- **WHEN** el sistema arranca y el productor ya ha creado el exchange, la cola y el binding
- **THEN** el sistema los reutiliza sin error y empieza a consumir

### Requirement: Formato del mensaje
El sistema SHALL interpretar el cuerpo de cada mensaje como JSON UTF-8 con la forma `{"id": string, "description": string, "detail": objeto JSON}`, que es la que publica el productor. Campos adicionales en el JSON MUST ignorarse.

#### Scenario: Mensaje válido
- **WHEN** llega un mensaje con cuerpo `{"id":"a1","description":"Alta","detail":{"petId":7}}`
- **THEN** el sistema obtiene `id` = `a1`, `description` = `Alta` y `detail` = `{"petId":7}`

#### Scenario: Campos desconocidos
- **WHEN** llega un mensaje válido que además incluye un campo `extra`
- **THEN** el sistema lo procesa igual que si no tuviera ese campo

### Requirement: Registro del mensaje en el log
Por cada mensaje válido recibido, el sistema SHALL escribir una entrada de log de nivel INFO que incluya su `id`, su `description` y su `detail` como JSON. Este registro es el primer paso del procesamiento de la notificación.

#### Scenario: Mensaje registrado
- **WHEN** se recibe el mensaje `{"id":"a1","description":"Alta","detail":{"petId":7}}`
- **THEN** el log contiene una entrada INFO con `a1`, `Alta` y `{"petId":7}`

#### Scenario: Confirmación manual registrada
- **WHEN** el mensaje `a1` se ha registrado en el log y el resto de pasos de su procesamiento han terminado bien
- **THEN** el sistema confirma el mensaje al broker (ACK manual) solo después de completar todos los pasos
- **AND** el log contiene, a continuación, una entrada INFO que indica que el ACK del mensaje `a1` se envió correctamente

### Requirement: Mensajes inválidos
Si el cuerpo de un mensaje no se puede interpretar como el formato esperado, el sistema SHALL registrar un error en el log y descartar el mensaje sin reencolarlo, y MUST seguir consumiendo los mensajes siguientes.

#### Scenario: Cuerpo que no es JSON
- **WHEN** llega un mensaje cuyo cuerpo es `esto no es json`
- **THEN** el log contiene una entrada de error sobre ese mensaje
- **AND** el mensaje no vuelve a la cola
- **AND** un mensaje válido publicado a continuación se registra con normalidad

### Requirement: Broker no disponible
El sistema SHALL arrancar aunque RabbitMQ no esté disponible y SHALL reintentar la conexión, empezando a consumir cuando el broker esté accesible. Cada intento de conexión MUST abandonarse tras el timeout configurado (por defecto 5 s).

#### Scenario: Arranque sin broker
- **WHEN** el sistema arranca y RabbitMQ no responde
- **THEN** la aplicación termina de arrancar y registra el fallo de conexión en el log

#### Scenario: El broker vuelve
- **WHEN** RabbitMQ pasa a estar disponible después del arranque
- **THEN** el sistema se conecta y consume los mensajes pendientes en la cola
