# SonarQube / coverage exceptions

## java:S2143 — `java.time` instead of `java.sql.Date` / `java.util.Date`

**Files:** `domain/model/Action.java`, `domain/model/Role.java`, JDBC repositories using `java.sql.Date`.

**Reason:** REST and persistence contracts expose legacy date fields consumed across UPYOG services. Migrating to `java.time` would change JSON serialization and Flyway-aligned column mapping without a coordinated platform migration.

**Suppression:** `@SuppressWarnings("java:S2143")` on body usage; legacy types use fully qualified names (no `java.util.Date` / `java.sql.Date` imports) so Sonar does not flag import lines.

## ActionRepository service-tree SQL (PostgreSQL)

**Rule:** cognitive complexity / integration coverage on recursive CTE helpers.

**Reason:** `getAllServicesQueryBuilder` uses PostgreSQL `WITH RECURSIVE` syntax that H2 in unit tests does not execute reliably. Hierarchy helpers are covered with mocked JDBC (`ActionRepositoryHierarchyMockTest`, `ActionRepositoryPrivateMethodsTest`) and MDMS paths (`ActionRepositoryMdmsTest`, `ActionRepositoryMdmsExtendedTest`).

## JaCoCo bundle gate (full module)

`jacoco:check` enforces **100% line and 100% branch** on the **full** `egov-accesscontrol` bundle (no class-level exclusions in `pom.xml`). `ActionRepository` is included in the gate and is covered by the MDMS/JDBC unit tests above. PostgreSQL-only recursive SQL remains the main integration gap; UAT on `_list`, `_get`, and `mdms/_get` is still required to validate MDMS and DB behaviour end-to-end.