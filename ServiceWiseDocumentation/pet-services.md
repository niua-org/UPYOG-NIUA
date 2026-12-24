# pet-services

> Generated from repository path `municipal-services/pet-services`. This page documents detected runtime configuration and source-code structure. Validate deployment-specific values against the environment/Helm chart used outside this repository.

## Purpose

Pet registration service.

## Responsibilities

- Own the `pet-services` business or platform capability within the UPYOG ecosystem.
- Expose synchronous APIs when controllers are present and publish/consume asynchronous events when Kafka configuration is present.
- Persist service-owned state through PostgreSQL/Flyway or delegate persistence through `egov-persister` YAML mappings.
- Integrate with common platform services such as gateway, user, MDMS, workflow, ID generation, localization, billing, collection, notification, audit, indexer, and searcher as configured.

## Features

- Stack: **Java/Spring Boot**
- Java version: **17**
- Spring Boot version: **3.2.2**
- HTTP port: **8080**
- Servlet/context path: **/pet-services**
- Detected controllers/API mappings: **5**
- Detected migrations: **7**
- Detected tests: **0** files

## Packages

| Package area | Files | Role |
| --- | --- | --- |
| builder | 1 source file(s) | Package area detected from source tree. |
| collection | 7 source file(s) | Package area detected from source tree. |
| config | 2 source file(s) | Spring beans, properties, and runtime configuration. |
| consumer | 3 source file(s) | Kafka/event consumers. |
| contracts | 9 source file(s) | Package area detected from source tree. |
| controller | 1 source file(s) | HTTP endpoints and request/response orchestration. |
| enums | 1 source file(s) | Package area detected from source tree. |
| event | 8 source file(s) | Package area detected from source tree. |
| mapper | 1 source file(s) | DTO/entity conversion. |
| model | 26 source file(s) | Request, response, DTO, and domain models. |
| producer | 2 source file(s) | Kafka/event producers. |
| ptr | 1 source file(s) | Package area detected from source tree. |
| repository | 4 source file(s) | Database or remote-service data access. |
| service | 10 source file(s) | Business orchestration and domain logic. |
| transaction | 4 source file(s) | Package area detected from source tree. |
| user | 4 source file(s) | Package area detected from source tree. |
| util | 6 source file(s) | Reusable helpers and cross-cutting functions. |
| validator | 3 source file(s) | Input and domain validation. |
| workflow | 7 source file(s) | Workflow transition/search integration and state handling. |

## Folder Structure

- `municipal-services/pet-services`: service root.
- `src/main/java`: Java source, package areas listed above when present.
- `src/main/resources`: application configuration, Flyway migrations, persister/indexer/searcher YAML, message resources.
- `src/test`: automated tests when present.
- `migration` or `db/migration`: Node/legacy SQL migrations when present.
- Dockerfiles are listed in the Deployment section.

## Entry Points

- `municipal-services/pet-services/src/main/java/org/egov/ptr/PetApplication.java`

## APIs

| Method | Endpoint | Controller | Input | Output | Authentication | Exceptions |
| --- | --- | --- | --- | --- | --- | --- |
| ANY | /pet-registration/_create | PetController.java | Request body follows service model/Swagger contract; validation is typically Bean Validation plus service validators. | Response follows DIGIT ResponseInfo pattern or service-specific model. | Gateway-authenticated unless listed in gateway open/mixed whitelist or explicitly anonymous. | Controller/service/repository/custom validation exceptions propagate through tracer/global handlers. |
| POST | /pet-registration/_search | PetController.java | RequestInfo and tenantId with optional query filters and pagination. | Application summaries and count; contact details are omitted. | Gateway-authenticated; citizen results are scoped to the caller. | Controller/service/repository/custom validation exceptions propagate through tracer/global handlers. |
| POST | /pet-registration/_detailsearch | PetController.java | RequestInfo; tenantId and applicationNumber, listOfApplicationNumbers, or ids query parameters. | Full application details with authorized contact information. | Gateway-authenticated; citizen results are scoped to the caller. | Missing search key, invalid tenant or decryption failures return domain errors. |
| POST | /pet-registration/_backfill | PetBackfillController.java | RequestInfo plus `batchSize`; optional `lastRegistrationId` query parameter resumes keyset paging. | Processed/updated counts, failed registration IDs, cursor, and remaining count. | Disabled unless `ptr.backfill.enabled=true`; additionally requires an EMPLOYEE with the state-level PTR_APPROVER role. | Disabled feature, invalid batch size, or unauthorized caller returns a domain exception. |
| POST | /pet-registration/_backfill/count | PetBackfillController.java | RequestInfo. | Count of legacy registrations still missing a user or address reference. | Same feature flag and role checks as `/_backfill`. | Disabled feature or unauthorized caller returns a domain exception. |
| ANY | /pet-registration/_update | PetController.java | Request body follows service model/Swagger contract; validation is typically Bean Validation plus service validators. | Response follows DIGIT ResponseInfo pattern or service-specific model. | Gateway-authenticated unless listed in gateway open/mixed whitelist or explicitly anonymous. | Controller/service/repository/custom validation exceptions propagate through tracer/global handlers. |
| ANY | /pet-registration/trigger-expire-petapplications | PetController.java | Request body follows service model/Swagger contract; validation is typically Bean Validation plus service validators. | Response follows DIGIT ResponseInfo pattern or service-specific model. | Gateway-authenticated unless listed in gateway open/mixed whitelist or explicitly anonymous. | Controller/service/repository/custom validation exceptions propagate through tracer/global handlers. |
| ANY | /pet-registration/trigger-advance-notification | PetController.java | Request body follows service model/Swagger contract; validation is typically Bean Validation plus service validators. | Response follows DIGIT ResponseInfo pattern or service-specific model. | Gateway-authenticated unless listed in gateway open/mixed whitelist or explicitly anonymous. | Controller/service/repository/custom validation exceptions propagate through tracer/global handlers. |

### API conventions

- Most backend services use DIGIT-style POST endpoints ending in `/_create`, `/_search`, `/_update`, `/_delete`, `/_count`, or `/_plainsearch`.
- Request payloads normally include `RequestInfo`; responses normally include `ResponseInfo` and one or more domain payload arrays/objects.
- Authentication is generally enforced at the gateway. Service-level security varies by service and must be checked before exposing routes directly.

## Business Flow

1. Client or another service reaches this service through Zuul/Spring Cloud Gateway or an internal cluster URL.
2. Gateway validates token state, enriches request headers such as user/correlation information, and performs RBAC checks where configured.
3. Controller validates the request and calls service-layer orchestration.
4. Service layer loads MDMS/configuration, performs domain validation, calls workflow/billing/idgen/user/location/localization/file-store integrations as required, and writes through repositories or Kafka topics.
5. Persistence events are consumed by `egov-persister`; indexing events are consumed by `egov-indexer`; notification events go to SMS/mail/user-event services.
6. The service returns a DIGIT-style response or publishes an asynchronous completion event.

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Gateway
    participant S as pet_services
    participant WF as egov-workflow-v2
    participant DB as PostgreSQL
    participant K as Kafka
    participant N as Notification/Audit/Indexer
    Client->>Gateway: HTTP request
    Gateway->>Gateway: auth, RBAC, correlation ID
    Gateway->>S: routed request
    S->>S: validate and orchestrate
    opt workflow-enabled action
      S->>WF: transition/search workflow
      WF-->>S: workflow state
    end
    opt synchronous persistence
      S->>DB: read/write via repository
      DB-->>S: result
    end
    opt async persistence/event
      S->>K: publish domain event
      K-->>N: consume for notification/audit/index
    end
    S-->>Gateway: response
    Gateway-->>Client: response
```

## Database

- **Tables detected from migrations:** eg_ptr_address_archive (legacy), eg_ptr_applicationdocuments, eg_ptr_petdetails, eg_ptr_registration, eg_ptr_renewalauditdetails, shedlock
- **Migration files:** 8
- **Repositories/JDBC classes:** 5
- **Entity/table-mapped classes:** 0

### Migration locations

- `municipal-services/pet-services/src/main/resources/db/migration`
- `municipal-services/pet-services/src/main/resources/db/migration/main`
- `municipal-services/pet-services/src/main/resources/db/migration/seed`

### Identity migration rollout

- The identity Flyway migration adds `user_uuid` and `address_id` and renames `eg_ptr_address` to `eg_ptr_address_archive` when it exists. The archive is read-only for legacy reads and backfill; new registrations and renewals do not write it. The second migration adds `additional_info` and `alternate_mobile_no`. The full address, including `doorNo` in `eg_user_address.additional_info` and coordinates in `eg_user_address.latitude`/`longitude`, is stored in egov-user. Deploy the egov-user address metadata migration and service before PET.
- Pause PET writes for the rollout. Apply both migrations, then switch the new service and the [upyog-configs #82](https://github.com/niua-org/upyog-configs/pull/82) persister together in a maintenance window; restart egov-persister with the new mapping before resuming writes. Do not run the new service with the old persister (identity is stripped and would be lost), or the new persister with the old service/schema (required columns and values are missing). Drain queued PET events and verify a smoke registration before resuming traffic.
- Enable `ptr.backfill.enabled` only for the migration window. Run `/_backfill/count`, then bounded `/_backfill` batches through port-forwarding as a state-level PTR_APPROVER; review failed IDs and remaining count. Retry failed rows from an empty cursor before disabling the flag. Backfill endpoints are intentionally not mapped in MDMS or exposed through the gateway.
- Apply [MDMS #380](https://github.com/niua-org/upyog-mdms-data-niuatt/pull/380) before clients use `/_detailsearch`; its role mappings remain in MDMS. Keep the archived address table for legacy reads and backfill only.
- List search is paginated; detail search requires an application number or IDs and returns all requested matches without pagination. Citizen list, count and detail searches include legacy applications submitted on their behalf when the authenticated mobile matches and the row has no `user_uuid`.
- The report in configs #82 resolves linked citizen name/mobile and prefers the encrypted application email, then egov-user email and legacy email. The PET report viewer policy grants access to these report fields. Deploy the report changes with the backend; do not release the backend independently of the existing PET frontend's citizen-registration and list/detail integration changes.
- The submitted root `emailId` is also encrypted in `eg_ptr_registration.additional_info` and restored in detail responses. To withhold the email from egov-user, submit it under `additionalInfo.emailId`; that value takes precedence and the root email is withheld. Alternate mobile is accepted as `alternateMobileNo` or the existing UI's `alternateNumber`, encrypted separately in `eg_ptr_registration.alternate_mobile_no`, and restored in detail responses. List summaries omit both fields. The existing PET UI does not yet collect consent, so it cannot explicitly select the withheld-email flow.
- Create and detail responses return the decrypted email in `emailId`, not duplicated in `additionalInfo`. Configure `ptr.decryption.abac.enabled` explicitly for the deployment's decryption policy.
- PET never creates citizen accounts; the former `egov.user.auto.create` setting is no longer used. Register new citizens through the separate user registration flow first. PET can resolve an existing citizen by mobile and name when no UUID is supplied; unmatched legacy backfill rows are reported as failures. Applicant `dob` is not required by PET and is not persisted.
- In the employee PET UI, search by mobile and verify an existing citizen using an OTP. If search returns no citizen, register through the user service with name, DOB and an OTP before submitting PET. The UI sends the resulting UUID; it does not switch the employee session to the citizen.
- To reuse an existing citizen without applicant name, mobile or DOB, send `userUuid` and its `addressId`. PET verifies the citizen is active in egov-user and the address belongs to them. Citizens may use only their own UUID; employees need the `PTR_CEMP` role for the city or state tenant.
- For citizen callers, PET binds the application to the authenticated citizen even when `userUuid` is omitted; submitted name or mobile cannot select another citizen.
- The PET contact encryption models are included in MDMS PR #380 alongside the detail-search access mappings.

### Repository locations

- `municipal-services/pet-services/src/main/java/org/egov/ptr/PetApplication.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/repository/DemandRepository.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/repository/IdGenRepository.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/repository/PetRegistrationRepository.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/repository/ServiceRequestRepository.java`

### Entity mapping locations

- Not present in this repository or not detected.

## Kafka

| Kafka/property | Topic or value |
| --- | --- |
| kafka.config.bootstrap_server_config | localhost:9092 |
| spring.kafka.consumer.value-deserializer | org.egov.tracer.kafka.deserializer.HashMapDeserializer |
| spring.kafka.consumer.key-deserializer | <secret-value> |
| spring.kafka.consumer.group-id | egov-location |
| spring.kafka.producer.key-serializer | <secret-value> |
| spring.kafka.producer.value-serializer | org.springframework.kafka.support.serializer.JsonSerializer |
| spring.kafka.consumer.properties.spring.json.use.type.headers | false |
| spring.kafka.listener.missing-topics-fatal | false |
| kafka.consumer.config.auto_commit | true |
| kafka.consumer.config.auto_commit_interval | 100 |
| kafka.consumer.config.session_timeout | 15000 |
| kafka.consumer.config.auto_offset_reset | earliest |
| kafka.producer.config.retries_config | 0 |
| kafka.producer.config.batch_size_config | 16384 |
| kafka.producer.config.linger_ms_config | 1 |
| kafka.producer.config.buffer_memory_config | 33554432 |
| ptr.kafka.create.topic | save-ptr-application |
| ptr.kafka.update.topic | update-ptr-application |
| kafka.topics.receipt.create | egov.collection.payment-create |
| persister.migration.batch.count.topic | migartion-batch-count |
| ptr.kafka.renew.topic | renew-ptr-application |
| kafka.topics.notification.sms | egov.core.notification.sms |
| kafka.topics.notification.email | egov.core.notification.email |
| kafka.topics.notification.fullpayment | egov.collection.receipt-create |
| kafka.topics.notification.pg.save.txns | update-pg-txns |
| egov.usr.events.create.topic | persist-user-events-async |
| kafka.topics.filestore | PDF_GEN_CREATE |

### Producers

- `municipal-services/pet-services/src/main/java/org/egov/ptr/producer/Producer.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/producer/SenderConfig.java`

### Consumers

- `municipal-services/pet-services/src/main/java/org/egov/ptr/consumer/PetNotificationConsumer.java`
- `municipal-services/pet-services/src/main/java/org/egov/ptr/consumer/ReceiptConsumer.java`

### Retry and dead-letter handling

- Standard services rely on Spring Kafka retry/container settings or the platform `tracer` library.
- `egov-persister` has an explicit dead-letter pattern (`egov-persister-deadletter`). Service-specific DLQ topics should be configured in deployment properties if required.

## Redis

- No explicit Redis configuration detected.

Cache strategy, TTLs, and key naming are normally configured in code/properties. When Redis is absent above, the service does not advertise a direct Redis dependency in its checked-in config.

## Workflow

Workflow integration is indicated by workflow packages/classes or egov-workflow-v2 host configuration.

Typical workflow-enabled services use `WorkflowIntegrator` or call `/egov-wf/process/_transition` with tenant, business service, action, assignee, and audit information. States/actions/transitions are owned centrally by `egov-workflow-v2` business service definitions.

## External Integrations

| Config key | Endpoint/host |
| --- | --- |
| spring.flyway.url | jdbc:postgresql://localhost:5432/petregistration |
| egov.idgen.host | https://dev.digit.org/ |
| workflow.host | http://egov-workflow-v2:8080/ |
| egov.user.host | http://localhost:8084/ |
| egov.location.host | https://dev.digit.org/ |
| egov.location.endpoint | boundarys/_search |
| egov.localization.host | https://dev.digit.org/ |
| egov.localization.search.endpoint | _search |
| egov.mdms.host | http://egov-mdms-service:8080/ |
| egov.mdms.search.endpoint | egov-mdms-service/v1/_search |
| upyog.mdms.v2.host | http://mdms-v2.egov:8080/ |
| upyog.mdms.v2.search.endpoint | mdms-v2/v1/_search |
| egbs.host | http://billing-service:8080/ |
| egbs.fetchbill.endpoint | billing-service/bill/v2/_fetchbill |
| egov.billingservice.host | http://billing-service:8080/ |
| egov.taxhead.search.endpoint | billing-service/taxheads/_search |
| egov.taxperiod.search.endpoint | billing-service/taxperiods/_search |
| egov.demand.create.endpoint | billing-service/demand/_create |
| egov.demand.update.endpoint | billing-service/demand/_update |
| egov.demand.search.endpoint | billing-service/demand/_search |
| egov.bill.gen.endpoint | billing-service/bill/v2/_fetchbill |
| egov.ui.app.host | https://dev.digit.org/ |
| egov.url.shortner.host | http://egov-url-shortening.egov:8080/ |
| egov.url.shortner.endpoint | egov-url-shortening/shortener |

```mermaid
sequenceDiagram
    participant S as pet_services
    participant MDMS
    participant User
    participant IdGen
    participant Billing
    participant Collection
    participant FileStore
    participant External
    S->>MDMS: master data lookup when configured
    S->>User: user/profile lookup when configured
    S->>IdGen: ID generation when configured
    S->>Billing: demand/bill integration when configured
    S->>Collection: payment/receipt integration when configured
    S->>FileStore: file metadata/object access when configured
    S->>External: third-party REST/SOAP/provider calls when configured
```

## Security

- Authentication is primarily gateway-mediated using OAuth/JWT/opaque-token flows and `x-user-info` request enrichment.
- Authorization uses RBAC metadata from `egov-accesscontrol`; endpoint whitelists exist in `zuul`/`gateway` properties.
- Validate whether this service has local security configuration before direct exposure; several services assume gateway isolation.
- Sensitive properties must be supplied through Kubernetes secrets or external config, not committed literal values.

## Configuration

- `municipal-services/pet-services/src/main/resources/application.properties`

### Key properties

| Property | Value / meaning |
| --- | --- |
| server.contextPath | /pet-services |
| server.servlet.context-path | /pet-services |
| server.port | 8080 |
| app.timezone | UTC |
| spring.datasource.driver-class-name | org.postgresql.Driver |
| spring.datasource.url | jdbc:postgresql://localhost:5432/petregistration |
| spring.datasource.username | postgres |
| spring.datasource.password | <secret-value> |
| spring.flyway.url | jdbc:postgresql://localhost:5432/petregistration |
| spring.flyway.user | postgres |
| spring.flyway.password | <secret-value> |
| spring.flyway.table | public |
| spring.flyway.baseline-on-migrate | true |
| spring.flyway.outOfOrder | true |
| spring.flyway.locations | classpath:db/migration/main |
| spring.flyway.enabled | true |
| kafka.config.bootstrap_server_config | localhost:9092 |
| spring.kafka.consumer.value-deserializer | org.egov.tracer.kafka.deserializer.HashMapDeserializer |
| spring.kafka.consumer.key-deserializer | org.apache.kafka.common.serialization.StringDeserializer |
| spring.kafka.consumer.group-id | egov-location |
| spring.kafka.producer.key-serializer | org.apache.kafka.common.serialization.StringSerializer |
| spring.kafka.producer.value-serializer | org.springframework.kafka.support.serializer.JsonSerializer |
| spring.kafka.consumer.properties.spring.json.use.type.headers | false |
| spring.kafka.listener.missing-topics-fatal | false |
| kafka.consumer.config.auto_commit | true |
| kafka.consumer.config.auto_commit_interval | 100 |
| kafka.consumer.config.session_timeout | 15000 |
| kafka.consumer.config.auto_offset_reset | earliest |
| kafka.producer.config.retries_config | 0 |
| kafka.producer.config.batch_size_config | 16384 |
| kafka.producer.config.linger_ms_config | 1 |
| kafka.producer.config.buffer_memory_config | 33554432 |
| ptr.kafka.create.topic | save-ptr-application |
| ptr.kafka.update.topic | update-ptr-application |
| kafka.topics.receipt.create | egov.collection.payment-create |

## Logging

- Platform services use Spring logging plus `tracer` for correlation IDs and structured exception responses.
- Gateway filters are responsible for request correlation; services should propagate correlation/user headers downstream.
- Audit events are emitted to Kafka/audit-service where configured.

## Exception Handling

- Common pattern: validation errors become `CustomException`/domain exceptions and are rendered by `tracer` or service-specific `GlobalExceptionHandler`.
- Controller-level `@Valid` handles Bean Validation for request models where annotations exist.
- Kafka consumers should be monitored for poison messages and retry loops.

## Testing

- Test files detected: **0**.
- Unit tests typically cover validators, services, query builders, and controllers.
- Integration tests require PostgreSQL, Kafka, Redis, and dependent services or mocks.

## Deployment

- `municipal-services/pet-services/src/main/resources/db/Dockerfile`

- Most Java services are built as executable JAR containers using Maven and the shared `core-services/build/maven/Dockerfile` pattern.
- Database migrations are packaged separately where `src/main/resources/db/Dockerfile` exists and run Flyway with `DB_URL`, `FLYWAY_USER`, `FLYWAY_PASSWORD`, `FLYWAY_LOCATIONS`, and `SCHEMA_TABLE`.
- Kubernetes/Helm manifests are not checked into this repository; deployment values are managed externally.

## Monitoring

- Health endpoints are usually Spring Actuator-backed, frequently exposed at `/health` because many services set `management.endpoints.web.base-path=/`.
- Gateway has additional OpenTelemetry/Jaeger-related configuration.
- Production deployments should scrape actuator/Prometheus endpoints, Kafka consumer lag, DB pool metrics, and JVM metrics.

## Performance

- Primary bottlenecks are database query complexity, Kafka consumer lag, synchronous inter-service calls, external provider latency, and JVM heap limits.
- Prefer indexed search columns, bounded page sizes, connection pool sizing, Redis for hot reference data, and async publication for slow side effects.
- Check thread pools and Kafka concurrency for write-heavy services.

## Common Problems

- Missing dependent service host property or DNS entry.
- Flyway migration order/table mismatch.
- Kafka topic not created or wrong consumer group.
- Gateway whitelist/RBAC misconfiguration.
- Redis/PostgreSQL connectivity issues.
- Java 17 services run with Java 8 images or legacy Java 8 services run with Java 17 images.

## Improvement Suggestions

- Add/refresh OpenAPI contracts for controllers that lack contract YAML.
- Add integration tests around workflow, billing, collection, and persister events.
- Externalize all secrets and remove defaults from deployment overlays.
- Standardize health, metrics, logging, and correlation-ID propagation.
- Normalize package names and remove duplicate/legacy code where the service has modern equivalents.
