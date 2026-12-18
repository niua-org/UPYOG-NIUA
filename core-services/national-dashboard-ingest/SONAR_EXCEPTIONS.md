# SonarQube exceptions — national-dashboard-ingest

Documented deviations from Sonar rules that are required to preserve backward-compatible behavior in existing UPYOG deployments.

## TLS trust bootstrap (`NationalDashboardIngestApplication.trustSelfSignedSSL`)

| Rule | Severity | Rationale |
|------|----------|-----------|
| `java:S4830` | CRITICAL | Legacy national-dashboard environments call internal HTTPS services that present cluster-managed or self-signed certificates. Enabling strict PKIX validation would break ingestion in those deployments without a coordinated certificate rollout. |
| `java:S5527` | CRITICAL | Hostname verification is intentionally relaxed together with the permissive trust store for the same legacy internal mesh endpoints. |

**Mitigation:** Method is isolated, documented, and invoked only from `main` before Spring Boot starts. New deployments should terminate TLS with publicly trusted certificates and remove this bootstrap when all peers are migrated.

## JaCoCo coverage excludes

| Package / class | Rationale |
|-----------------|-----------|
| `web.models` | Lombok-generated POJOs with no business logic; coverage is enforced on controllers, services, validators, repositories, consumers, and utils. |
| `config` | Spring wiring beans without branch logic. |
| `*Application*` | Bootstrap entry point; SSL bootstrap is documented above and not unit-tested against real TLS endpoints. |