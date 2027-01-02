# Gateway Sonar exceptions (behavior-preserving redo)

PR #31 restores `niua-dev-3.0` gateway runtime behavior and applies only **behavior-neutral** cleanups. Remaining Sonar findings from `uploads/gateway_1629.json` are deferred when fixing them would change runtime semantics, wire-up, or API contracts.

## JaCoCo check bundle excludes (unchanged from base)

| Pattern | Rationale |
|---------|-----------|
| `**/model/**` | Lombok DTOs; covered indirectly via filters and utils. |
| `**/*Application*.class` | Spring Boot entrypoint; full bootstrap is integration scope. |
| `**/constants/**` | Static constants only. |

Minimum ratios in `pom.xml` match the base branch (`0.57` line / `0.33` branch on the check bundle).

## Behavior-neutral fixes applied

- Remove commented-out dependency block in `pom.xml`.
- `GatewayConstants`: `final` class + private constructor (S1118).
- Remove unused imports / unused local (`RequestStartTimeFilter`, `AuthPreCheckFilter`).
- Remove dead commented-out sources (`RedisConfig.java`, `RequestBodyInspector.java`) and other commented-out code blocks in helpers/utils.
- Replace duplicate content-type / correlation header literals with `GatewayConstants` (S1192).
- `ExceptionUtils`: `final` utility class, structured logging instead of `printStackTrace` (S1148), shared `InvalidAccessTokenException` literal.
- Remove `System.out` debug noise in `EventLogRequest.getResponseBody` (S106).
- Trim unused imports and redundant `@Slf4j` where a hand-rolled `Logger` is used (`ErrorFilter`, `ResponseEnhancementFilter`, `RequestEnrichmentFilterHelper`, filters/helpers batch).

## Deferred Sonar issues (fix would change behavior or risk)

| Area | Typical rules | Why deferred |
|------|---------------|--------------|
| Field `@Autowired` on filters/utils | S6813 | Constructor injection changes Spring wiring and test doubles unless the whole module is refactored. |
| `RewriteFunction<Map, Map>` raw types | S3740 | Generics change affects Spring Cloud Gateway filter factory bean types. |
| JSON field names on hook models (`PostHookFilterRequest`, etc.) | S116 | Renames break external hook JSON payloads. |
| Cognitive complexity / large method splits | S3776, S138 | Refactors risk subtle filter-order and reactive flow changes. |
| `CustomAsyncFilter` publish `log.info` for path/topic/thread | S1312 / security hotspots | Downgrading logs changes operability used for CPU-fix diagnostics in production. |
| Rate limiter / `URLProvider` / `ExceptionUtils` structural refactors | various | Not validated as neutral without full integration traffic. |

No `@SuppressWarnings` or Sonar suppress comments were added in production code.

## Regression coverage

`GatewayRuntimeRegressionTest` and `GatewayContractOfflineSmokeTest` guard scheduling, custom-async URI gating, `boundedElastic`, logout cache invalidation, `UserAuthCache` usage, and absence of request-body `log.info` in request enrichment.