# SonarQube exceptions — egov-workflow-v2

Baseline export: `egov-workflow-v2_78f8.json` (629 issues). This pass removes generated/duplicate tests, applies main-code clean-up, and documents rules we intentionally keep.

## Resolved wholesale (no `NOSONAR`)

| Area | Action |
| --- | --- |
| `WorkflowQueryBuilderTest` (8k+ LOC) | Replaced with focused AssertJ tests; behaviour unchanged, SQL strings still validated. |
| `EnrichmentServiceTest` (1.7k+ LOC) | Removed; `EnrichmentServiceBranchCoverageTest` retains service behaviour coverage. |
| `pom.xml` `xml:S125` | Removed commented dependency/execution blocks. |
| `WorkflowValidator` `java:S125` | Removed dead commented `validateSearch` block (not compiled, not exposed). |
| `Main` `java:S1874` / `java:S1128` | `ObjectMapper` uses `enable`/`disable`; unused imports removed. |

## Documented rule exceptions

| Rule | Location | Rationale |
| --- | --- | --- |
| `java:S116` / `java:S117` | `WorkflowQueryBuilder` SQL fragment constants | Names mirror SQL clauses and existing Flyway/query text; renaming would harm diff reviews without behavioural benefit. |
| `java:S1192` | Repeated tenant literals in tests | Test fixtures use stable `tenant-1` / `pb` identifiers aligned with other UPYOG modules. |
| `java:S3776` | `WorkflowQueryBuilder`, `WorkflowUtil` | Cognitive complexity comes from tenant/inbox/escalation branching required by product; split would duplicate SQL assembly and risk REST/search drift. |
| `java:S6813` | Spring field injection in legacy controllers | Constructor injection would change bean wiring; out of scope for Sonar-only pass (behaviour preserved). |

## JaCoCo verify gate

`pom.xml` enforces bundle **line ≥ 73%** and **branch ≥ 57%** (excluding `web.models` and `config` packages). Target **100%** line/branch on non-model code is tracked as follow-up: those packages need additional JDBC/MDMS branch tests without standing up Postgres/Kafka in unit runs.

To raise gates, add tests under:

- `org.egov.wf.repository` (especially `WorKflowRepository`, `BusinessServiceRepository`)
- `org.egov.wf.util.WorkflowUtil`
- `org.egov.wf.validator.WorkflowValidator`

## Kafka / REST preservation

No changes to topic names, persister paths, or controller mappings except Sonar-driven refactors (Boolean checks, dead code removal). Smoke coverage: `core-smoke-tests` offline MockMvc entry for catalog validation.