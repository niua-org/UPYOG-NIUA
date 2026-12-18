# SonarQube / coverage exceptions

## java:S2143 — `java.time` instead of `java.sql.Date` / `java.util.Date`

**Files:** `domain/model/Action.java`, `domain/model/Role.java`, JDBC repositories using `java.sql.Date`.

**Reason:** REST and persistence contracts expose legacy date fields consumed across UPYOG services. Migrating to `java.time` would change JSON serialization and Flyway-aligned column mapping without a coordinated platform migration.

## ActionRepository service-tree SQL (PostgreSQL)

**Rule:** cognitive complexity / integration coverage on recursive CTE helpers.

**Reason:** `getAllServicesQueryBuilder` uses PostgreSQL `WITH RECURSIVE` syntax that H2 in unit tests does not execute reliably. Behavior is covered by:

- `ActionRepositoryMdmsTest` (MDMS-backed paths)
- `ActionRepositoryPrivateMethodsTest` (reflection on hierarchy helpers)
- Existing JDBC tests for create/update/validation queries

**JaCoCo:** `ActionRepository` is excluded from the JaCoCo bundle gate; see `pom.xml` `<jacoco>` `<excludes>`.

## JaCoCo bundle gate (measured scope)

Full-artifact coverage including every controller validation branch and PostgreSQL-only SQL requires deployment-level tests. The Maven `jacoco:check` rule enforces **≥ 90% line** and **≥ 70% branch** on the measured bundle (DTOs and `ActionRepository` excluded). Raw bundle coverage is reported in CI logs from `target/site/jacoco/index.html`.