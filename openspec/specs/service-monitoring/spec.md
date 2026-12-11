# service-monitoring Specification

## Purpose

Endpoints operativos del servicio (salud e información, incluida la versión del componente), la política de versionado semántico de esa versión y el formato del log con request id.

## Requirements

### Requirement: Endpoint de salud
El sistema SHALL exponer `GET /actuator/health` con el estado global y el de cada componente, incluido RabbitMQ (`rabbit`), sin mostrar detalles internos de los componentes (versiones, hosts ni credenciales).

#### Scenario: Broker disponible
- **WHEN** RabbitMQ está accesible y se consulta `GET /actuator/health`
- **THEN** la respuesta es 200 con `status` = `UP` y el componente `rabbit` en `UP`
- **AND** el componente `rabbit` no incluye `details`

#### Scenario: Broker caído
- **WHEN** RabbitMQ no está accesible y se consulta `GET /actuator/health`
- **THEN** la respuesta es 503 con `status` = `DOWN` y el componente `rabbit` en `DOWN`

### Requirement: Endpoint de información
El sistema SHALL exponer `GET /actuator/info` con información de Java, del sistema operativo y del build del componente: `build.name`, `build.artifact`, `build.version` y `build.time`.

#### Scenario: Consulta de info
- **WHEN** se consulta `GET /actuator/info`
- **THEN** la respuesta es 200 e incluye las secciones `java`, `os` y `build`
- **AND** `build.artifact` es `notification-consumer` y `build.version` es la versión con la que se construyó el componente

### Requirement: Versionado semántico del componente
La versión del componente SHALL seguir Semantic Versioning 2.0.0 (`MAJOR.MINOR.PATCH`, con sufijo de pre-release opcional como `-SNAPSHOT`) y MUST incrementarse en cada cambio entregado: MAJOR si rompe la compatibilidad de la API REST o del formato de mensaje aceptado, MINOR si añade funcionalidad compatible, PATCH si solo corrige errores. El build MUST fallar si la versión no cumple el formato.

#### Scenario: Versión publicada en info
- **WHEN** el componente se construye con la versión `0.1.0`
- **THEN** `GET /actuator/info` devuelve `build.version` = `0.1.0`

#### Scenario: Versión con formato inválido
- **WHEN** se intenta construir el componente con la versión `1.0` o `v1.0.0`
- **THEN** el build falla indicando que la versión no cumple Semantic Versioning

#### Scenario: Nueva funcionalidad compatible
- **WHEN** se entrega un cambio que añade funcionalidad sin romper la API ni el formato de mensaje partiendo de `0.1.0`
- **THEN** la versión entregada es `0.2.0`

### Requirement: Exposición limitada
El sistema MUST exponer por HTTP solo los endpoints de Actuator `health` e `info`.

#### Scenario: Endpoint no expuesto
- **WHEN** se consulta `GET /actuator/env` o `GET /actuator/beans`
- **THEN** la respuesta es 404

### Requirement: Formato del log
El sistema SHALL escribir el log en consola y en archivo con el mismo patrón legible (no JSON). Cada línea MUST incluir fecha y hora con zona, nivel, nombre del hilo, request id (vacío si no hay), clase que escribe, número de línea y mensaje. El archivo MUST rotar para no crecer sin límite.

#### Scenario: Línea de log en consola y archivo
- **WHEN** el sistema registra un mensaje durante una petición con request id `abc-123`
- **THEN** la consola y el archivo de log contienen la misma línea con la fecha, el nivel, el hilo, `abc-123`, la clase, la línea y el mensaje

#### Scenario: Log fuera de una petición
- **WHEN** el sistema registra un mensaje sin request id (por ejemplo, al arrancar)
- **THEN** la línea tiene el mismo formato con el campo de request id vacío

#### Scenario: Rotación del archivo
- **WHEN** el archivo de log supera su tamaño máximo o cambia el día
- **THEN** se archiva y se empieza uno nuevo, conservando un número limitado de archivos

### Requirement: Request id en peticiones HTTP
Cada petición HTTP SHALL tener un request id: el de la cabecera `X-Request-Id` si es válido (1 a 64 caracteres de `[A-Za-z0-9._-]`) o uno generado (UUID) si falta o no es válido. El sistema SHALL devolverlo en la cabecera `X-Request-Id` de la respuesta e incluirlo en todas las líneas de log del procesamiento de esa petición, aunque cambie de hilo.

#### Scenario: Cabecera recibida
- **WHEN** un cliente hace `GET /api/v1/stats` con `X-Request-Id: abc-123`
- **THEN** la respuesta lleva `X-Request-Id: abc-123`
- **AND** las líneas de log de esa petición incluyen `abc-123`

#### Scenario: Sin cabecera
- **WHEN** un cliente hace una petición sin `X-Request-Id`
- **THEN** la respuesta lleva `X-Request-Id` con un UUID generado

#### Scenario: Cabecera inválida
- **WHEN** un cliente envía `X-Request-Id` con más de 64 caracteres o con caracteres no permitidos
- **THEN** se ignora y la respuesta lleva un UUID generado

### Requirement: Request id en el consumo de mensajes
Al procesar un mensaje de la cola, el sistema SHALL usar como request id el `message-id` AMQP del mensaje (el `id` que asigna el productor) o uno generado si no lo tiene, e incluirlo en todas las líneas de log de su procesamiento.

#### Scenario: Mensaje con message-id
- **WHEN** se consume un mensaje con `message-id` `a1`
- **THEN** las líneas de log de su procesamiento incluyen `a1` como request id

#### Scenario: Mensaje sin message-id
- **WHEN** se consume un mensaje sin `message-id`
- **THEN** las líneas de log de su procesamiento incluyen un request id generado
