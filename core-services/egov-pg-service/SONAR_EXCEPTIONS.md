# SonarQube exceptions — `egov-pg-service`

Export: `upyog_core-services-egov-pg-service-pr-2023` (**616** issues on branch `niua-dev-3.0` at analysis time).

## Resolved in this change set

All findings that apply to code present on `niua-dev-3.0` were addressed via refactors and unit tests (naming, dead code, constructor injection, SLF4J, duplicated literals, test assertions, validator null-safety, and related code smells). Vulnerabilities tied to payment-gateway crypto protocols are documented below.

## Documented exceptions (cannot change without breaking gateways)

| Rule / topic | Location | Reason |
|--------------|----------|--------|
| Weak cipher / static IV (S5542, S3329, etc.) | `AtomEncryption`, `AuthEncryption` | NTTDATA/Atom payment spec requires **AES/CBC/PKCS5Padding** with provider-defined IV handling. Marked `// NOSONAR` with protocol justification. |

## Not applicable on `niua-dev-3.0` at export time

The Sonar export included **~104** issues on classes/paths that were not on the analyzed `master` snapshot (e.g. early ICICI/Razorpay-only deltas). On `niua-dev-3.0` those modules exist and were fixed and covered in this PR rather than listed as N/A.

## JaCoCo

Per-class line and branch minimum **1.0** (`pom.xml`), excluding only `org.egov.pg.Main`.