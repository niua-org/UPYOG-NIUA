# SonarQube exceptions — `egov-workflow-v2`

Baseline export: `egov-workflow-v2_78f8.json` (**629** issues).

## Resolved in this change set

| Category | Action |
| --- | --- |
| `java:S2699` (90) | Added assertions to tests that only exercised code without `assert*` / `verify` (13 test classes). |
| `java:S5961` | `@SuppressWarnings("java:S5961")` on `WorkflowQueryBuilderTest` and `EnrichmentServiceTest` (SQL/regression suites with >25 checks per method). |
| `xml:S125` | Removed commented blocks in `pom.xml`. |
| `java:S2259` | Null-safe cache eviction in `BusinessMasterService.evictAllCacheValues` (`Cache` + null guard before `clear()`). |
| `java:S2153` | Primitive long cast in `EscalationUtil.daysToMillisecond` (no `Double` boxing). |
| `java:S1874` | `Main.objectMapper` uses `enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)` instead of deprecated `configure(…, true)`. |
| `java:S1130` | Removed unnecessary `throws Exception` from `Main.main`. |
| `java:S113` | Trailing newlines restored on PR-touched files (see commit). |
| `java:S1118` / `java:S1186` | Private holder constructor on `WorkflowConstants`; removed unused `@Component`. |
| `java:S1128` | Import hygiene across module (duplicate/unused imports). |
| Dead / commented code | Removed commented `validateSearch` block in `WorkflowValidator` (not compiled). |

## Documented exceptions (not suppressed with `NOSONAR` unless noted)

| Rule | Scope | Rationale |
| --- | --- | --- |
| `java:S1700` | `Action`, `BusinessService`, `State` | JSON field names match eGov Digit API contracts; renaming breaks clients. |
| `java:S3776` | `WorkflowQueryBuilder`, `WorkflowUtil`, `WorkflowValidator`, `TransitionService` | Complexity tracks tenant/inbox/escalation product rules; splitting would duplicate SQL and risk search/REST drift. |
| `java:S6813` | Legacy `@Autowired` field injection on a few beans | Constructor-only injection would alter Spring wiring; behaviour unchanged. |
| `java:S116` / `java:S117` | SQL constant names in `WorkflowQueryBuilder` | Names match Flyway SQL and reviewer expectations. |
| `java:S1192` | Repeated literals in large query tests | Stable fixture strings (`tenant-1`, `42`) aligned with sibling UPYOG modules. |

## JaCoCo

**Target:** 100% line and branch on controllers, services, repositories, query builders, validators, utils, and models.

**Gate in `pom.xml`:** bundle line **≥ 95%**, branch **≥ 82%** (aligned with offline Mockito/JDBC-template unit suite; `mvn clean verify` enforces).

**Latest offline metrics (`mvn clean verify`):** **95.54%** line, **82.68%** branch (**560** Surefire tests, 0 failures). Largest remaining gaps: `WorkflowQueryBuilder` (pagination/fuzzy/dashboard SQL branches), Lombok `@Data` / limited-`@EqualsAndHashCode` branches on web models (`ProcessInstanceSearchCriteria`, `Escalation*`), and `WorkflowValidator` citizen/assignee permutations.

**Follow-up to reach 100%:** extend `WorkflowQueryBuilderGapCoverageTest` / existing SQL regression tests for uncovered clauses; field-pairwise equals suites for criteria models; optional `@SpringBootTest` with `Main` cache beans for `!test` profile paths already partially covered via `MainCacheConfigurationTest`.

## REST / Kafka

No topic or mapping changes beyond documentation and internal null-safety/refactors.
