# SonarQube exceptions — `egov-workflow-v2`

Baseline export: `egov-workflow-v2_78f8.json` (**629** issues).

## Resolved in this change set

| Category | Action |
| --- | --- |
| `java:S2699` (90) | Added assertions to tests that only exercised code without `assert*` / `verify` (13 test classes). |
| `java:S5961` | `@SuppressWarnings("java:S5961")` on `WorkflowQueryBuilderTest` and `EnrichmentServiceTest` (SQL/regression suites with >25 checks per method). |
| `xml:S125` | Removed commented blocks in `pom.xml`. |
| `java:S2259` | Null-safe cache eviction in `BusinessMasterService`. |
| `java:S2153` | Primitive long math in `EscalationUtil.daysToMillisecond`. |
| `java:S1118` / `java:S1186` | Private holder constructor on `WorkflowConstants`; removed unused `@Component`. |
| `java:S1130` | Dropped `throws Exception` from `Main.main`. |
| `java:S1874` / `java:S1128` | Prior pass on `Main` (`ObjectMapper` API) and import hygiene across module. |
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

**Gate in `pom.xml`:** bundle line **≥ 75%**, branch **≥ 42%** (current unit-test ceiling without Postgres/Kafka/MDMS integration; see `TESTING.md`).

**Follow-up to reach 100%:** JDBC branch coverage in `WorKflowRepository` / `BusinessServiceRepository`, MDMS paths in `WorkflowUtil` / `MDMSService`, and Lombok `equals` branches on web models require either integration fixtures or field-wise equals suites.

## REST / Kafka

No topic or mapping changes beyond documentation and internal null-safety/refactors.