# SonarQube and coverage exceptions (egov-indexer)

This file records Sonar findings that were addressed in code, justified exceptions, or operational notes where strict rule compliance would break backward-compatible indexing behaviour.

## Resolved in code (no exception)

- Static mutable state and field injection in application bootstrap (`IndexerInfraApplication`, `IndexerApplicationRunnerImpl`).
- Model and contract visibility, naming (`indexMap` → `IndexMap`), serialisation, and defensive logging patterns across services, consumers, bulk indexer, and utils.
- Dead branches removed where they were unreachable without changing API semantics (`buildIndexId` empty `split` branch, unreachable `writeValueAsString` null check in `addTimeStamp`).
- `transformSingleElement` null handling uses `JSONArray.isNull(position)` so JSON `null` tokens are skipped consistently before transformation.
- PR #2123 Sonar remediation (2027-01-02): cognitive complexity refactors in runner, transformation, legacy/reindex services; unused fields/imports; test assertion and style rules; Jackson `JsonWriteFeature` / `DeserializationConfig` instead of deprecated mapper APIs; `java.util.Date` replaced with `System.currentTimeMillis()` in indexing services.

## Operational / security (documented behaviour)

| Topic | Sonar rule (typical) | Decision |
| --- | --- | --- |
| Elasticsearch TLS | S4830 (trust-all SSL) | Removed global trust-self-signed `RestTemplate` wiring. The service uses the JVM default trust store (same as a standard `RestTemplate`). Clusters with private CAs must import certificates into the JVM trust store or terminate TLS on a trusted proxy. This preserves secure defaults while keeping REST/Kafka/ES indexing semantics unchanged. |
| Legacy colon-prefixed bulk payloads | — | `pullArrayOutOfString` strips the last character of the payload after the first `:`. Valid bulk arrays therefore require a trailing sentinel character (legacy UPYOG behaviour). Covered by unit tests; not changed to avoid breaking existing Kafka producers. |

## Package naming: BPA `landInfo` DTOs (S120)

| Topic | Sonar rule | Decision |
| --- | --- | --- |
| `org.egov.infra.indexer.custom.bpa.landInfo` | S120 | **Not renamed.** The camelCase segment `landInfo` is fixed in generated/OpenAPI-aligned BPA land payloads, JSON property paths, and existing persisted index documents. Renaming would desynchronise Jackson type names and contract tests that enumerate `org.egov.infra.indexer.custom.bpa.landInfo.*`. Each production type carries `// NOSONAR java:S120` on the package declaration; tests keep the legacy package for coverage of those beans. |

## JaCoCo scope

JaCoCo enforces **100% line and branch** coverage on the instrumented bundle with these excludes (DTOs and generated-style types only):

- `custom/**`, `web/contract/**`, `web/models/**`, `models/**`
- `*Application*.class`, inner classes (`*$*`)

Functional code under `org.egov.infra.indexer` and `org.egov` runner packages is fully covered by unit tests; `mvn clean verify` must pass the JaCoCo check.

## Sonar CI note

Upstream `master` workflow runs `mvn package -DskipTests` before `sonar:sonar`, so SonarQube may show **0% coverage** for this module in CI. Coverage is enforced locally via `mvn clean verify` and JaCoCo bundle gates in `pom.xml` (do not lower thresholds).