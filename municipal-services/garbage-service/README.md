# Garbage Service

Spring Boot microservice for municipal garbage collection applications in the UPYOG/NIUA platform.

## Overview

The service covers the garbage application lifecycle:

- Owner and tenant applications for one property, including floor-wise tenant units
- Workflow for apply, verify, edit, approve, and reject
- Owner-only disconnect, permanent disconnect, and reconnect
- Monthly demand generation for active approved connections
- Payment updates from collection events
- SMS notifications

Application `id` is a random UUID. `owner_uuid` and `tenant_uuid` store the owner and tenant user ids.

## Tech Stack

| Component      | Version                        |
|----------------|--------------------------------|
| Java           | 17                             |
| Spring Boot    | 3.2.2                          |
| Database       | PostgreSQL                     |
| Migration      | Flyway                         |
| Message Broker | Apache Kafka                   |
| Scheduler lock | ShedLock                       |
| API Docs       | SpringDoc OpenAPI              |
| Build Tool     | Maven                          |

## Dependencies

- `tracer` 2.9.1-SNAPSHOT — request tracing and `CustomException` handling
- `enc-client` 2.9.0 — encryption client
- `mdms-client` 2.9.0-SNAPSHOT — master data lookups
- `digit-models` 1.0.0-SNAPSHOT — collection payment contracts
- `shedlock` 5.10.2 — single-runner billing scheduler

## Configuration

Override these in `src/main/resources/application.properties`:

```properties
server.port=1235
server.servlet.context-path=/gc-services

spring.datasource.url=jdbc:postgresql://<host>:5432/<db>
spring.datasource.username=<username>
spring.datasource.password=<password>

spring.flyway.url=jdbc:postgresql://<host>:5432/<db>
spring.flyway.user=<username>
spring.flyway.password=<password>
spring.flyway.table=garbage_service_schema

kafka.config.bootstrap_server_config=<kafka-host>:9092
spring.kafka.consumer.group-id=egov-grbg-services

workflow.context.path=http://<workflow-host>
egov.billing.host=http://<billing-host>
egov.mdms.host=http://<mdms-host>
egov.user.host=http://<user-service-host>
egov.idgen.host=http://<idgen-host>
egov.pt.host=http://<property-service-host>
```

Id formats:

| Number | Format |
|--------|--------|
| Application | `GC-AP-[CITY.CODE]-[fy:yyyy-yy]-[SEQ_GC_AP_NUM]` |
| Garbage | `GC-[CITY.CODE]-[fy:yyyy-yy]-[SEQ_GC_NUM]` |
| Disconnect | `GC-DISC-[CITY.CODE]-[fy:yyyy-yy]-[SEQ_GC_DISC_NUM]` |
| Reconnect | `GC-REC-[CITY.CODE]-[fy:yyyy-yy]-[SEQ_GC_REC_NUM]` |
| Permanent disconnect | `GC-PDISC-[CITY.CODE]-[fy:yyyy-yy]-[SEQ_GC_PDISC_NUM]` |

The workflow JSON files under `src/main/resources/Workflow` are loaded by posting them to egov-workflow-v2. They are not applied on service startup.

Workflow business services:

| Flow | Business service |
|------|------------------|
| Application | `garbage-service` |
| Disconnect and permanent disconnect | `DisconnectGarbageConnection` |
| Reconnect | `garbage-reconnection` |

Disconnect and reconnect workflow business ids are the connection-log `request_no`, not the application number.

## Building and running

```bash
mvn clean install -DskipTests
mvn spring-boot:run
java -jar target/garbage-service-1.0.0.jar
```

The service listens on port **1235** at `/gc-services`.

Swagger UI:

```
http://localhost:1235/gc-services/index.htmlag
```

## API

All paths are under the context path `/gc-services`. Requests use the eGov `RequestInfo` wrapper.

| Method | Path | Description |
|--------|------|-------------|
| POST | `/garbage/v1/_create` | Create owner and tenant applications |
| POST | `/garbage/v1/_update` | Workflow update, including disconnect, permanent disconnect, and reconnect |
| POST | `/garbage/v1/_search` | Search applications. Body field is `searchCriteria` |
| POST | `/garbage/v1/_count` | Count applications for the same search filters |
| POST | `/garbage/connection/_history` | Connection history by `propertyId` or `applicationNo` |
| POST | `/garbage/v1/_bill` | Monthly rent bills and payments for `applicationNo` |
| POST | `/garbage/v1/_trigger` | Run monthly billing for a date |

Search behaviour:

- `applicationNumber` matches `application_no` or a connection-log `request_no`
- Workflow roles `GC_CEMP`, `GC_VERIFIER`, and `GC_APPROVER` can see every application
- Other users only see applications linked to their owner, tenant, creator, or co-owner uuid
- A search by application number or garbage number returns documents, connection logs, co-owners, and child applications

## Database

Flyway runs `src/main/resources/db/migration/ddl/` and records versions in `garbage_service_schema`.

| Table | Description |
|-------|-------------|
| `ug_gc_application` | Application. `id` is `VARCHAR(64)` |
| `ug_gc_specification` | Collection type, property type, category, and floor |
| `ug_gc_document` | Uploaded documents |
| `ug_gc_connection_log` | Disconnect, reconnect, and permanent-disconnect requests |
| `ug_gc_connection_log_target` | Applications included in a connection request |
| `ug_gc_monthly_rent_payment` | Monthly bill and payment rows |
| `ug_gc_bill_generate` | Scheduler bill-generation log |
| `shedlock` | Scheduler lock |

One active application is allowed per property and floor. Permanently disconnected and rejected applications are excluded from that unique index.

## Kafka

Writes go to the persister. Search reads PostgreSQL.

| Topic | Purpose |
|-------|---------|
| `save-garbage-application` | Insert applications |
| `update-garbage-application` | Update applications |
| `save-garbage-connection-log` | Insert a connection log |
| `update-garbage-connection-log` | Update a connection log |
| `save-garbage-monthly-bill` | Insert a monthly payment row |
| `save-garbage-scheduler-log` | Insert a scheduler log |
| `egov.collection.payment-create` | Collection payment events |
| `egov.core.notification.sms` | SMS notifications |

## Integrated services

| Service | Purpose |
|---------|---------|
| egov-workflow-v2 | Application and connection-lifecycle workflow |
| billing-service | Demand create, update, and search |
| egov-mdms-service | Rates and master data |
| user-service | Owner and tenant users |
| egov-idgen | Application, garbage, and request numbers |
| property-services | Property lookup while creating an application |
| egov-persister | Kafka persistence into the tables above |

## Project structure

```
src/main/java/org/egov/garbageservice/
├── web/controllers/   # REST endpoints
├── web/models/        # Request, response, and domain models
├── service/           # Application, workflow, billing, user, and scheduler logic
├── repository/        # JDBC search and Kafka publish
├── kafka/             # Producers and the payment consumer
├── config/            # Service properties and OpenAPI
├── enums/             # Shared enumerations
└── util/              # Constants, idgen, and user helpers
```

Persister SQL lives in `src/main/resources/garbage-services.yml`.
