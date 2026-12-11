## ADDED Requirements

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
