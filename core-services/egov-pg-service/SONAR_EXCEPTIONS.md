# SonarQube exceptions — `egov-pg-service`

Export: `upyog_core-services-egov-pg-service-pr-2023` (**616** issues on branch `niua-dev-3.0` at analysis time).

## Resolved in this change set

All findings that apply to code present on `niua-dev-3.0` were addressed via refactors and unit tests (naming, dead code, constructor injection, SLF4J, duplicated literals, test assertions, validator null-safety, and related code smells). Vulnerabilities tied to payment-gateway crypto protocols are documented below.

## Documented exceptions (cannot change without breaking gateways)

| Rule / topic | Location | Reason |
|--------------|----------|--------|
| S115 / S116 | `TransactionType` | Enum values `Debit` / `Credit` match persisted billing contracts. |
| S115 | `TransactionQueryBuilder` (`searchTxnSql`) | Internal SQL fragment name; wire SQL unchanged. |
| S115 / S116 | `AxisGateway`, `ICICIGateway`, `PayGovGateway`, `PaytmGateway`, `PayuGateway`, `PhonepeGateway`, `RazorpayGateway`, `NttdataGateway` | Gateway request/response field and config names match vendor APIs. |
| S115 / S116 | `AtomEncryption`, `AuthEncryption`, `Hex` | NTTDATA/Atom protocol helper identifiers. |
| S115 | `NotificationUtil` (`localizationFetchFailed`) | Log message field; not an enum-style constant name. |
| Weak cipher / static IV (S5542, S3329, etc.) | `AtomEncryption`, `AuthEncryption` | NTTDATA/Atom payment spec requires **AES/CBC/PKCS5Padding** with provider-defined IV handling. Marked `// NOSONAR` with protocol justification. |
| NTT merchant API credential | `application.properties` → `nttdata.merchant.api.credential`; env `NTTDATA_MERCHANT_API_PASSWORD` | Loaded via `NttdataPropertyKeys`, not Java literals (`EnrichmentService`, `NttdataGateway`). **Rotate** per environment via env override. |
| Atom refund signature key | `application.properties` → `nttdata.refund.signature.hash.key`; env `NTTDATA_REFUND_SIGNATURE_HASH_KEY` | Externalized for Sonar S2068; rotate in production via env. |

## Not applicable on `niua-dev-3.0` at export time

The Sonar export included **~104** issues on classes/paths that were not on the analyzed `master` snapshot (e.g. early ICICI/Razorpay-only deltas). On `niua-dev-3.0` those modules exist and were fixed and covered in this PR rather than listed as N/A.

## JaCoCo

Per-class line and branch minimum **1.0** (`pom.xml`), excluding only `org.egov.pg.Main`.