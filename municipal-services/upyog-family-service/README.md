# Family Service (`upyog-family-service`)

The **UPYOG Family Service** manages the household/family registry, member lifecycle, consent verification, declared member assets (urban/rural properties, income, vehicles), state family registry synchronization, and workflow approvals for Urban Local Bodies (ULBs) in UPYOG.

Workflow notification setup (MDMS channels, localization `_upsert`, extension points, and environment keys) is documented in [docs/notification-guide.md](docs/notification-guide.md).

---

## Overview & Technology Stack

- **Artifact**: `org.upyog:upyog-family-service` (`1.0.0-SNAPSHOT`)
- **Framework**: Spring Boot `3.2.2`
- **Java Version**: Java `17`
- **Database**: PostgreSQL with Flyway (`src/main/resources/db/migration/ddl`, schema history table `ug_family_schema_version`)
- **Messaging**: Apache Kafka + `egov-persister` (`src/main/resources/persister/family-persister.yml`)
- **Cache**: Redis (OTP challenge, attempt tracking, and consent tokens)
- **API Docs**: SpringDoc OpenAPI (`2.3.0`)
  - Swagger UI: `http://localhost:8092/family/swagger-ui.html`
  - OpenAPI Spec: `http://localhost:8092/family/v3/api-docs`

---

## Prerequisites & Build

### Prerequisites
- Java 17+
- Maven 3.6+
- PostgreSQL 12+
- Apache Kafka
- Redis

### Build & Run
```bash
# Build
mvn -f municipal-services/upyog-family-service/pom.xml clean install

# Run unit tests
mvn -f municipal-services/upyog-family-service/pom.xml test

# Run service
java -jar municipal-services/upyog-family-service/target/upyog-family-service-1.0.0-SNAPSHOT.jar
```

---

## Service Dependencies

| Service | Purpose |
|---|---|
| `egov-user` | Citizen/employee lookup, Aadhaar/login v2 integration, privileged role checks |
| `egov-idgen` | ID generation (`family.id`, `family.member.id`, `family.application.num`, `rural.property.id`) |
| `egov-mdms-service` | Master data & configuration (`Family`, `common-masters`, `PropertyTax`) |
| `egov-persister` | Asynchronous persistence of family, extended detail, asset, and document events |
| `egov-workflow-v2` | Workflow transitions for business service `family-service` (`src/main/resources/workflow/family-service.json`) |
| `egov-filestore` | FileStore URL/existence verification for uploaded proof documents |
| `egov-otp` | Family join/member OTP creation and validation |
| `requester-services-dx` | Aadhaar OTP verification (`/aadhaar/v1/_verifyOtp`) |
| `property-services` | Urban property lookup for consent/OTP flows (`/property-services/property/_search`) |

---

## API Endpoints

Base Context Path: `/family` (default port `8092`)

### Family Lifecycle (`FamilyController`, `FamilyProfileController`) — `/v1/family`

| Endpoint | Method | Description |
|---|---|---|
| `/v1/family/_create` | `POST` | Register a new family unit with HoF, members, address, and member details |
| `/v1/family/_search` | `POST` | Search family units with hydrated members, details, and documents |
| `/v1/family/_update` | `POST` | Update family details and transition workflow status |
| `/v1/family/_split` | `POST` | Split selected active members from a parent family into a new family unit |
| `/v1/family/_merge` | `POST` | Merge two active family units into a surviving family |
| `/v1/family/_sendOtp` | `POST` | Send OTP to HoF for family member join authorization |
| `/v1/family/_verifyOtp` | `POST` | Verify HoF OTP and issue a short-lived consent token |
| `/v1/family/_details` | `POST` | Fetch family profile details |
| `/v1/family/aadhaar/_checkHof` | `POST` | Check whether an Aadhaar-verified citizen is Head of Family |

### Member Lifecycle (`FamilyMemberController`) — `/v1/member`

| Endpoint | Method | Description |
|---|---|---|
| `/v1/member/_add` | `POST` | Add a new member to an existing family |
| `/v1/member/_join` | `POST` | Join an existing family using verified consent token |
| `/v1/member/_leave` | `POST` | Exit/deactivate a member from a family (with exit reason/date) |

### Head of Family (`FamilyHeadController`) — `/v1/head`

| Endpoint | Method | Description |
|---|---|---|
| `/v1/head/_assign` | `POST` | Reassign Head of Family role to another active verified member |
| `/v1/head/_isHof` | `POST` | Check HoF status for a user |

### Dashboard & State Registry Sync (`FamilyDashboardController`, `StateFamilySyncController`)

| Endpoint | Method | Description |
|---|---|---|
| `/v1/dashboard/_search` | `POST` | Fetch aggregated family dashboard metrics |
| `/v1/state/_sync` | `POST` | Synchronize state family registry record |
| `/v1/state/_search` | `POST` | Search synced state family records |
| `/v1/state/_details` | `GET` | Fetch state family sync details |
| `/v1/state/_jitProvision` | `POST` | Just-in-time provision state family members into UPYOG |
| `/v1/state/_login` | `POST` | State family login orchestration |

### Declared Assets (`RuralPropertyController`, `UrbanPropertyController`, `IncomeController`, `VehicleController`)

| Base Path | Endpoints | Method | Description |
|---|---|---|---|
| `/v1/rural-property` | `/_create`, `/_update`, `/_search`, `/_delete`, `/_generateId` | `POST` | CRUD for rural properties + IdGen ID generation (`rural.property.id`) |
| `/v1/urban-property` | `/otp/_send`, `/otp/_verify`, `/consent/_validate` | `POST` | Urban property owner OTP & consent validation |
| `/v1/income` | `/_create`, `/_update`, `/_search`, `/_delete` | `POST` | Manage member income records & proof documents |
| `/v1/vehicle` | `/_create`, `/_update`, `/_search`, `/_delete` | `POST` | Manage member vehicle records & RC proof documents |

---

## Kafka Topics

### Persister Topics (`src/main/resources/persister/family-persister.yml`)

| Topic | Purpose |
|---|---|
| `save-ug-family` | Persist new family, audit snapshot, address details, members, extended member details, documents, and lineage |
| `update-ug-family` | Update family, address details, members, extended member details, and write audit records |
| `save-ug-user-property` | Persist/update urban & rural properties, ownership, audit records, and property proof `ug_family_document` |
| `save-ug-user-income` | Persist/update income declarations, audit records, and salary/tax proof `ug_family_document` |
| `save-ug-user-vehicle` | Persist/update vehicle declarations, audit records, and RC proof `ug_family_document` |

### Additional Event & Notification Topics (`application.properties`)

| Property | Default Topic | Purpose |
|---|---|---|
| `family.kafka.split.topic` | `split-ug-family` | Family split event |
| `family.kafka.merge.topic` | `merge-ug-family` | Family merge event |
| `family.kafka.add.member.topic` | `add-ug-family-member` | Member added event |
| `family.kafka.leave.family.topic` | `leave-ug-family-member` | Member exit event |
| `family.kafka.assign.hof.topic` | `assign-ug-family-hof` | HoF assignment event |
| `kafka.topics.notification.sms` | `egov.core.notification.sms` | Outbound OTP/SMS notifications |

---

## Database Schema & Flyway Migrations

Migrations are located in `src/main/resources/db/migration/ddl/`:

- **Core Family Tables**: `ug_family`, `ug_family_audit`, `ug_family_member`, `ug_family_document`, `ug_family_lineage`, `ug_state_family_sync`
- **Address & Extended Member Details**: `ug_family_address_details`, `ug_family_member_bank_details`, `ug_family_member_agriculture_land_details`, `ug_family_member_educational_details`, `ug_family_member_pob_details`, `ug_family_member_relation_details`
- **Asset & Audit Tables**: `ug_user_property`, `ug_user_urban_property`, `ug_user_rural_property`, `ug_user_property_owner`, `ug_user_property_audit`, `ug_user_property_owner_audit`, `ug_user_income`, `ug_user_income_audit`, `ug_user_vehicle`, `ug_user_vehicle_audit`

Key migration scripts:
- `V20261019150000__create_ug_family_tables.sql` — Base family, member, document, lineage, and state sync tables
- `V20261129133000__create_family_asset_tables.sql` — Property, income, and vehicle tables with audit tables
- `V20261202221500__create_family_address_and_member_detail_tables.sql` — Family address & extended member detail tables (voter, divyang, bank, agri-land, education, POB, relation)
- `V20261203213500__add_doc_proofs_to_address_details.sql` — Adds `address_proof_filestore_id` and makes `electricity_bill_filestore_id` optional on `ug_family_address_details`
- `V20261204113500__allow_gst_in_income_identifier_type.sql` — Expands `ug_user_income.identifier_type` check constraint to allow `'PAN'`, `'TAN'`, `'GST'`, `'GSTIN'`

---

## MDMS Masters & Validation Rules

### MDMS Masters Referenced
- **`Family` module**: `Relationship`, `ProfileCast`, `FamilyConfiguration`, `Occupation`, `PropertyOwnership`, `ElectricityConsumptionFrom`, `VehicleTypes`, `FuelType`, `TaxIdTypes`
- **`common-masters` module**: `MartialStatus`, `EducationDetails`, `LandUnits`, `Districts`, `DisabilityType`
- **`PropertyTax` module**: `PropertyType`, `UsageCategory`, `PropertyOwnershipType`, `OwnerShipCategory`

### Key Domain Rules
- **Fail-Closed MDMS Validation**: Category, occupation, vehicle type, fuel type, property masters, and income identifier types validate fail-closed against MDMS when configured.
- **Identity & Document Formats**:
  - Voter ID validated against `^[A-Z]{3}[0-9]{7}$`
  - Unmasked 12-digit relation Aadhaar validated against UIDAI format `^[2-9][0-9]{11}$` plus Verhoeff checksum
  - Asset proof documents (`Property.document`, `Income.salaryProofDocument`, `Income.taxProofDocument`, `Vehicle.rcDocument`) are persisted locally in `ug_family_document` with server-generated UUIDs, server-resolved ownership, and guarded persister upserts (`WHERE ug_family_document.owner_id = EXCLUDED.owner_id AND ug_family_document.owner_type = EXCLUDED.owner_type`)
- **Income Rules**: `annualIncome` must be strictly greater than zero (`> 0`); `identifierType` supports `PAN`, `TAN`, `GST`, `GSTIN`.
- **Address & Spouse Rules**: Divorced/unmarried empty spouse stubs are safely skipped; `electricityBillFilestoreId` and `addressProofFilestoreId` are optional.

---

## Environment Configuration

Key properties in `src/main/resources/application.properties`:

| Property | Default |
|---|---|
| `server.port` | `8092` |
| `server.servlet.context-path` | `/family` |
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/FamilyService` |
| `spring.flyway.locations` | `classpath:/db/migration/ddl` |
| `spring.flyway.table` | `ug_family_schema_version` |
| `spring.kafka.bootstrap-servers` | `localhost:9092` |
| `spring.redis.host` / `spring.redis.port` | `localhost` / `6379` |
| `egov.idgen.host` | `http://localhost:8088` |
| `egov.user.host` | `http://localhost:8181` |
| `egov.mdms.host` | `http://localhost:8097` |
| `egov.workflow.host` | `http://localhost:8280` |
| `egov.filestore.host` | `http://localhost:8099` |
| `egov.otp.host` | `http://localhost:8082` |
| `requester.services.dx.host` | `http://localhost:8811` |
| `property.service.host` | `http://localhost:8812/` |
| `family.workflow.business.service` | `family-service` |
