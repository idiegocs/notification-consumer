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

### Added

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
