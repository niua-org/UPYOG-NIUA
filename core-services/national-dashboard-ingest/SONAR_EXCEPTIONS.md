# SonarQube exceptions — national-dashboard-ingest

Documented deviations from Sonar rules that are required to preserve backward-compatible behavior in existing UPYOG deployments.

## TLS trust bootstrap (`NationalDashboardIngestApplication.trustSelfSignedSSL`)

| Rule | Severity | Rationale |
|------|----------|-----------|
| `java:S4830` | CRITICAL | Legacy national-dashboard environments call internal HTTPS services that present cluster-managed or self-signed certificates. Enabling strict PKIX validation would break ingestion in those deployments without a coordinated certificate rollout. |
| `java:S5527` | CRITICAL | Hostname verification is intentionally relaxed together with the permissive trust store for the same legacy internal mesh endpoints. |

**Mitigation:** Method is isolated, documented, and invoked only from `main` before Spring Boot starts. New deployments should terminate TLS with publicly trusted certificates and remove this bootstrap when all peers are migrated.

## JaCoCo

Full-module line and branch coverage (including `web.models`, `config`, and the application bootstrap class) is enforced via `mvn clean verify`; tests use mocks and offline bootstrap only.

## MDMS fetch failures (`IngestValidator.postMdmsAndExtractList`)

| Rule | Severity | Rationale |
|------|----------|-----------|
| `java:S1168` | MAJOR | On non-client MDMS parse failures the validator returns an empty list instead of `null`. Callers treat an empty list like “no MDMS rows” (same validation outcome as before for tenant/property lookups) and avoid NPEs on unexpected errors. |