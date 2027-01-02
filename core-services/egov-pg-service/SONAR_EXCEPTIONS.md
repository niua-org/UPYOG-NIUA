# SonarQube exceptions — `egov-pg-service`

Export: `pr-2131-egov-pg-service-v2.tsv` (**220** issues).

## Summary

| Category | Count |
|----------|------:|
| Fixed in code (refactors, naming, tests, complexity) | **215** |
| Documented exceptions (UUID below) | **5** |

No `// NOSONAR` and no blanket Sonar exclusions in `pom.xml`.

## Documented exceptions (UUID → rationale)

| UUID | Rule | Location | Reason |
|------|------|----------|--------|
| `76be9499-3074-4cc7-8f4c-f1e18b3cab1a` | S2143 | `AuditableContract` | Shared eGov finance contract; `java.util.Date` fields match upstream JSON and services. |
| `6e35ffd2-be2a-4131-84dc-4e158f80efe7` | S2143 | `BusinessDetails` | Billing contract model from collection-service; migrating to `java.time` would break deserialization. |
| `a0a97f2d-c900-4343-bf46-6a198ac38fba` | S2143 | `BusinessDetailsRequestInfo` | Same as `BusinessDetails`. |
| `bec635a7-53cc-4314-a08d-4d16758886c2` | S2143 | `Instrument` | Collection instrument payload uses `Date` in persisted finance APIs. |
| `2bf044d5-0085-4fa0-8650-058eef70ffe9` | S2143 | `PgDetail` | PG detail contract aligned with external `java.util.Date` timestamps. |

## Notable code fixes (no exception)

- `TransactionType`: enum constants renamed to `DEBIT` / `CREDIT` with `@JsonProperty("Debit")` / `@JsonProperty("Credit")` for wire compatibility.
- NTT AUTH encrypt/decrypt keys: `NttdataPropertyKeys` + `application.properties` / env (`NTTDATA_AUTH_DECRYPT_KEY`, `NTTDATA_AUTH_ENCRYPT_KEY`).
- Gateway field/config naming (S115/S116), nested-try refactors, cognitive complexity splits, test assertions and parameterized tests.
- Job packages renamed to `dailyreconciliation` / `earlyreconciliation` (S120).

## Secrets / credentials

| Item | Configuration |
|------|----------------|
| NTT merchant API credential | `nttdata.merchant.api.credential` → env `NTTDATA_MERCHANT_API_PASSWORD` |
| NTT refund signature hash | `nttdata.refund.signature.hash.key` → env `NTTDATA_REFUND_SIGNATURE_HASH_KEY` |
| NTT AUTH keys | `nttdata.auth.decrypt.key` / `nttdata.auth.encrypt.key` → env overrides |

## JaCoCo

Per-class line and branch minimum **1.0** (`pom.xml`), excluding only `org.egov.pg.Main`.