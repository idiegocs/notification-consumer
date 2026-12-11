# broker-consumption-stats Specification

## Purpose

Consulta por REST de las estadísticas que el broker mantiene para el exchange y la cola de notificaciones: qué datos se devuelven, de dónde salen, cómo se responde cuando el broker o los recursos no están disponibles y su documentación OpenAPI.

## Requirements

### Requirement: Consulta de estadísticas de consumo
El sistema SHALL exponer `GET /api/v1/stats`, que responde 200 con JSON con las estadísticas del broker para el exchange y la cola configurados (por defecto `notify.exchange` y `notify.messages`) y el instante UTC en que se obtuvieron (`collectedAt`). Los datos MUST obtenerse del broker en cada petición, sin caché.

#### Scenario: Consulta con broker disponible
- **WHEN** un cliente hace `GET /api/v1/stats` y el broker está accesible
- **THEN** la respuesta es 200 con `Content-Type: application/json`
- **AND** contiene un objeto `exchange`, un objeto `queue` y `collectedAt`

#### Scenario: Los datos reflejan el estado actual
- **WHEN** se publican 3 mensajes en el exchange entre dos consultas
- **THEN** el total de mensajes publicados en el exchange de la segunda respuesta es 3 mayor que el de la primera

### Requirement: Estadísticas del exchange
El objeto `exchange` SHALL incluir `name`, `type`, `publishedIn` (mensajes publicados en el exchange), `publishedOut` (mensajes enrutados a colas) y sus tasas en mensajes por segundo, `publishInRate` y `publishOutRate`, tal como los informa el broker.

#### Scenario: Exchange con mensajes publicados
- **WHEN** el broker informa para `notify.exchange` publish_in = 5 y publish_out = 5
- **THEN** `exchange` contiene `name` = `notify.exchange`, `type` = `direct`, `publishedIn` = 5 y `publishedOut` = 5

### Requirement: Estadísticas de la cola
El objeto `queue` SHALL incluir `name`, `messages`, `messagesReady`, `messagesUnacknowledged`, `consumers`, `delivered` (entregas y gets), `acknowledged`, `redelivered`, y las tasas `deliverRate` y `ackRate` en mensajes por segundo, tal como los informa el broker.

#### Scenario: Cola con mensajes pendientes y este consumidor conectado
- **WHEN** la cola tiene 5 mensajes listos y el consumidor de esta aplicación está conectado
- **THEN** `queue` contiene `messages` = 5, `messagesReady` = 5 y `consumers` ≥ 1

### Requirement: Recursos sin actividad
Cuando el broker no tenga todavía contadores de actividad para el exchange o la cola, el sistema SHALL devolver esos contadores y tasas con valor 0 en lugar de omitirlos o fallar.

#### Scenario: Exchange recién creado
- **WHEN** el exchange existe pero nunca se ha publicado en él
- **THEN** la respuesta es 200 con `publishedIn` = 0, `publishedOut` = 0, `publishInRate` = 0 y `publishOutRate` = 0

### Requirement: Recurso inexistente
Si el exchange o la cola configurados no existen en el broker, el sistema SHALL responder 404 con un cuerpo `application/problem+json` que indique qué recurso falta.

#### Scenario: La cola no existe
- **WHEN** un cliente hace `GET /api/v1/stats` y la cola configurada no existe en el broker
- **THEN** la respuesta es 404 `application/problem+json` y su `detail` menciona el nombre de la cola

### Requirement: Estadísticas no disponibles
Si la API de estadísticas del broker no responde dentro del timeout configurado (por defecto 5 s), no es accesible o rechaza las credenciales, el sistema SHALL responder 503 con un cuerpo `application/problem+json` sin detalles internos del broker (URL, credenciales ni trazas).

#### Scenario: Broker caído
- **WHEN** un cliente hace `GET /api/v1/stats` y la API de management no responde
- **THEN** la respuesta es 503 `application/problem+json` en un máximo aproximado del timeout configurado

#### Scenario: Credenciales rechazadas
- **WHEN** la API de management responde 401 a la petición del sistema
- **THEN** la respuesta es 503 `application/problem+json` y el cuerpo no contiene el usuario ni la URL del broker

### Requirement: Independencia del consumo
Un fallo al consultar las estadísticas MUST NOT afectar al consumo de mensajes de la cola.

#### Scenario: Management caído y AMQP disponible
- **WHEN** la API de management no responde pero la conexión AMQP sí funciona
- **THEN** `GET /api/v1/stats` responde 503 y los mensajes de la cola se siguen consumiendo y registrando

### Requirement: Documentación OpenAPI
El sistema SHALL publicar la descripción OpenAPI 3 de su API REST en `GET /v3/api-docs` y una interfaz Swagger UI en `/swagger-ui.html`. El documento MUST incluir la versión del componente y describir `GET /api/v1/stats` con sus respuestas 200, 404 y 503, y la cabecera opcional `X-Request-Id`.

#### Scenario: Documento OpenAPI
- **WHEN** un cliente hace `GET /v3/api-docs`
- **THEN** la respuesta es 200 con un documento OpenAPI 3 cuya `info.version` es la versión del componente
- **AND** describe `GET /api/v1/stats` con las respuestas 200, 404 y 503 y el parámetro de cabecera `X-Request-Id`

#### Scenario: Swagger UI
- **WHEN** un usuario abre `/swagger-ui.html` en el navegador
- **THEN** se muestra Swagger UI con la API del servicio
