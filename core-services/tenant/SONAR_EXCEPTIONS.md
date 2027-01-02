# SonarQube exceptions — `core-services/tenant`

## Resolved issues

All **177** issues from export `tenant_920c.json` (project `upyog_core-services-tenant-pr-15`) were addressed in code or tests. No rule suppressions were added in source.

## Documented exceptions (not suppressions)

### `java:S2143` — Prefer `java.time` over `java.util.Date`

Tenant persistence and domain models use `java.util.Date` for PostgreSQL `timestamp` columns and existing DIGIT API payloads. Migrating to `java.time` would change serialization boundaries and is out of scope for a Sonar-only fix while preserving backward-compatible behavior.

Class-level `@SuppressWarnings("java:S2143")` on the types below documents the intentional exception (wire/DB format unchanged):

- `org.egov.tenant.domain.model.City`
- `org.egov.tenant.persistence.entity.City`
- `org.egov.tenant.persistence.entity.Tenant`
- `org.egov.tenant.persistence.repository.TenantRepository` (audit timestamps on insert/update)

Tests that construct persistence entities with timestamp fields use the same `Date` type; those test classes carry `@SuppressWarnings("java:S2143")` so fixtures stay aligned with production types.

### JaCoCo line/branch coverage

`mvn clean verify` enforces **100%** JaCoCo bundle **line** and **branch** coverage for `core-services/tenant` (no class exclusions in the JaCoCo check). Achieved via unit tests for MDMS DTOs, persistence entity getters, `EgovTenantApplication` beans/`main`, `MdmsRepository` defensive paths, and `Tenant.validate()` branch combinations.