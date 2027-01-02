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
- Constructor injection on filters/utils (`CustomAsyncFilter`, `PostEventLogFilter`, `Producer`, `EventLoggerUtil`, `URLProvider`, `GatewayApplication`).
- `RewriteFunction` / request body maps typed as `Map<String, Object>` across filter helpers and `EventLogRequest`.
- Hook DTO JSON names preserved via `@JsonProperty` with conventional Java field names (`PreHookFilterRequest`, `PostHookFilterRequest`).
- Cognitive complexity reduced in `CorrelationIdFilterHelper`, `CommonUtils`, and `ExceptionUtils` via private method extraction only.
- `URLProvider` hook maps held on the component instance (no static mutation from instance methods).

## Deferred Sonar issues (fix would change behavior or risk)

| Area | Typical rules | Why deferred |
|------|---------------|--------------|
| `CustomAsyncFilter` publish `log.info` for path/topic/thread | S1312 / security hotspots | Downgrading logs changes operability used for CPU-fix diagnostics in production. |
| `RbacFilterHelper` missing-user path uses `RuntimeException` | S112 | `ExceptionUtils` maps failures to eGov error JSON using the exception simple name; `ResponseStatusException` would change the `Errors[].code` field while status stays 500. |

No `@SuppressWarnings` or Sonar suppress comments were added in production code.

## Regression coverage

`GatewayRuntimeRegressionTest` and `GatewayContractOfflineSmokeTest` guard scheduling, custom-async URI gating, `boundedElastic`, logout cache invalidation, `UserAuthCache` usage, and absence of request-body `log.info` in request enrichment.