# Changelog

All notable changes to the Garbage Service are documented here.

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

---

## [Unreleased]

### Added
- Application API on context path `/gc-services`: `_create`, `_update`, `_search`, `_count`, `/garbage/connection/_history`, `/garbage/v1/_bill`, and `/garbage/v1/_trigger`
- Owner and tenant applications for one property, with floor-wise tenant units
- Owner-only disconnect, permanent disconnect, and reconnect, stored in `ug_gc_connection_log` and tracked by `request_no`
- Workflow business services `garbage-service`, `DisconnectGarbageConnection`, and `garbage-reconnection`
- Consolidated schema `V20260627143000__gc_schema.sql` for `ug_gc_application`, `ug_gc_specification`, `ug_gc_document`, `ug_gc_connection_log`, `ug_gc_connection_log_target`, `ug_gc_monthly_rent_payment`, and `ug_gc_bill_generate`
- ShedLock table `V20260729130000__create_shedlock_table.sql` and a nightly demand scheduler
- Kafka persister topics `save-garbage-application`, `update-garbage-application`, `save-garbage-connection-log`, `update-garbage-connection-log`, `save-garbage-monthly-bill`, and `save-garbage-scheduler-log`
- Payment consumer on `egov.collection.payment-create` that writes `ug_gc_monthly_rent_payment`
- Search by application number or connection-log request number
- Role-limited search: `GC_CEMP`, `GC_VERIFIER`, and `GC_APPROVER` see every application; other users see only their own
- Search, count, bills, connection history, and manual billing require the caller. A client cannot skip that check with `isSchedulerCall`
- Profile updates from an application are limited to the owner or tenant, and only that user or a garbage employee can submit them
- JavaDoc on the public service, repository, billing, scheduler, and idgen methods

### Changed
- Context path from `/garbage-service` to `/gc-services`
- Account model replaced by `GarbageApplication`. `ug_gc_application.id` is a `VARCHAR(64)` UUID
- `owner_uuid` and `tenant_uuid` hold the user ids. The separate application `uuid` column is removed
- Create and update are published to the persister. Search and count read PostgreSQL
- Monthly billing runs only for approved applications whose connection status is active
- Flyway history table is `garbage_service_schema`

### Removed
- `/garbage-accounts`, `/garbage-bills`, `/garbage-accounts-scheduler`, `/garbage-common`, `/garbage-excel`, and `/garbage-sms` endpoints
- Legacy `eg_grbg_*` tables, direct JDBC insert and update methods, and `seq_ug_gc_application_id`

---

## [1.0.0] — LTS Dependency Upgrade

### Changed
- **Java** upgraded from 11 to **17 (LTS)** — long-term support release; enables records, sealed classes, pattern matching preview, and improved GC
- **Spring Boot** upgraded from 2.7.x to **3.2.2 (LTS)** — built on Spring Framework 6.x, requires Jakarta EE 10 namespace (`jakarta.*`)
- **PostgreSQL driver** (`org.postgresql:postgresql`) upgraded to **42.7.1** — latest stable/LTS-aligned release with security patches
- **Flyway** upgraded to version managed by Spring Boot 3.2.2 parent — supports PostgreSQL 15+
- **Apache POI** (`poi-ooxml`) upgraded to **5.4.1** — LTS-aligned release with CVE fixes over 4.x
- **JaVers** (`javers-core`) upgraded to **7.8.6** — compatible with Java 17 and Spring Boot 3
- **SpringDoc OpenAPI** upgraded to **2.3.0** (`springdoc-openapi-starter-webmvc-ui`) — replaces `springfox` and springdoc 1.x; compatible with Spring Boot 3
- **jsoup** upgraded to **1.17.2** — LTS-aligned with security hardening
- **commons-io** upgraded to **2.8.0** — compatible with Java 17 module system
- **Jackson** (`jackson-datatype-jsr310`) version managed by Spring Boot 3.2.2 parent (2.16.x) — Java 8 date/time module aligned with LTS Jackson release
- **egov-tracer** upgraded to `2.9.1-SNAPSHOT` — compatible with Spring Boot 3 and Java 17
- **enc-client** upgraded to `2.9.0` — Jakarta namespace compatible; Kafka transitive deps excluded to avoid version conflicts
- **mdms-client** upgraded to `2.9.0-SNAPSHOT` — aligned with Spring Boot 3 parent
- Maven compiler source and target explicitly set to `17` in `pom.xml`
- `javax.*` imports replaced with `jakarta.*` across all controllers, models, and services (Spring Boot 3 / Jakarta EE 10 requirement)
- OpenTelemetry auto-configurations excluded (`SpringWebMvc6InstrumentationAutoConfiguration`, `SpringWebInstrumentationAutoConfiguration`) — incompatibility between `opentelemetry-instrumentation-api 2.1.0` pulled by tracer and the version managed by Spring Boot 3.2.2
- Management tracing disabled (`management.tracing.enabled=false`) and all OTEL exporters set to `none` for local/non-observability deployments

### Removed
- Spring Boot 2.x parent and all transitive Spring Framework 5.x dependencies
- `springfox-swagger` replaced entirely by SpringDoc OpenAPI 2.x
- `javax.validation` and `javax.servlet` imports (superseded by `jakarta.*`)

---

## [0.0.1-SNAPSHOT] — Initial Release

### Added
- `GarbageAccountController` with create, update, search, fetch, and pay-now endpoints
- `GarbageBillController` with create, update, and search endpoints
- Core domain models: `GarbageAccount`, `GarbageBill`, `GrbgApplication`, `GrbgAddress`, `GrbgCharge`, `GrbgCollection`, `GrbgCollectionUnit`, `GrbgCollectionStaff`, `GrbgDocument`, `GrbgCommercialDetails`
- `GarbageAccountService` with full lifecycle management and workflow integration
- `GarbageBillService` with billing-service demand and bill orchestration
- `DemandService` and `BillService` for billing-service API integration
- `WorkflowService` for egov-workflow-v2 process transition and action lookup
- `UserService` for citizen user creation and search
- `MdmsService` for master data lookups
- `NotificationService` for SMS and email dispatch
- PostgreSQL persistence with JDBC and Spring Data JPA
- Flyway database migration support
- Kafka producer `GarbageProducer` for account save/update events
- `GarbageAccountRowMapper`, `GarbageBillRowMapper` for result set mapping
- Query builders for all entity types
- `GrbgConstants` and `GrbgUtils` utility classes
- `ResponseInfoFactory` for standard eGov response wrapping
- `RequestInfoWrapper` for inbound request deserialization
- HTML email template `GrbgBillEmailTemplate.html`
- Apache POI Excel utility `ExcelUtils` for report generation
- JaVers core for object-level audit diffing
