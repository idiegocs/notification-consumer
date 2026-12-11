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
