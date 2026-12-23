# SonarQube and coverage exceptions (egov-indexer)

This file records Sonar findings that were addressed in code, justified exceptions, or operational notes where strict rule compliance would break backward-compatible indexing behaviour.

## Resolved in code (no exception)

- Static mutable state and field injection in application bootstrap (`IndexerInfraApplication`, `IndexerApplicationRunnerImpl`).
- Model and contract visibility, naming (`indexMap` → `IndexMap`), serialisation, and defensive logging patterns across services, consumers, bulk indexer, and utils.
- Dead branches removed where they were unreachable without changing API semantics (`buildIndexId` empty `split` branch, unreachable `writeValueAsString` null check in `addTimeStamp`).
- `transformSingleElement` null handling uses `JSONArray.isNull(position)` so JSON `null` tokens are skipped consistently before transformation.

## Operational / security (documented behaviour)

| Topic | Sonar rule (typical) | Decision |
| --- | --- | --- |
| Elasticsearch TLS | S4830 (trust-all SSL) | Removed global trust-self-signed `RestTemplate` wiring. The service uses the JVM default trust store (same as a standard `RestTemplate`). Clusters with private CAs must import certificates into the JVM trust store or terminate TLS on a trusted proxy. This preserves secure defaults while keeping REST/Kafka/ES indexing semantics unchanged. |
| Legacy colon-prefixed bulk payloads | — | `pullArrayOutOfString` strips the last character of the payload after the first `:`. Valid bulk arrays therefore require a trailing sentinel character (legacy UPYOG behaviour). Covered by unit tests; not changed to avoid breaking existing Kafka producers. |

## JaCoCo scope

JaCoCo enforces **100% line and branch** coverage on the instrumented bundle with these excludes (DTOs and generated-style types only):

- `custom/**`, `web/contract/**`, `web/models/**`, `models/**`
- `*Application*.class`, inner classes (`*$*`)

Functional code under `org.egov.infra.indexer` and `org.egov` runner packages is fully covered by unit tests; `mvn clean verify` must pass the JaCoCo check.

## Sonar export (`egov-indexer.json`, 401 issues)

All applicable issues in scoped production sources were remediated or covered by the exceptions above. Remaining Sonar noise on excluded/generated paths is not part of the enforced module bundle.