# Changelog

All notable changes to `advertisement-service` are documented in this file.

## [2026-12-15] - Backfill, Search Split, Encryption & Archive Migration

### Added
- **Flyway Migrations**:
  - `V20261204102600__adv_add_demand_cancel_failure.sql`: Added `eg_adv_demand_cancel_failure` table for persisting failed demand cancellations.
  - `V20261204122800__adv_add_alternate_mobile_no.sql`: Added `alternate_mobile_no` to `eg_adv_booking_detail` and `eg_adv_booking_detail_audit`.
  - `V20261211154200__adv_add_additional_info.sql`: Added `additional_info JSONB` to active `eg_adv_*` tables (excluding legacy applicant/address tables).
  - `V20261215100500__adv_archive_legacy_tables.sql`: Renamed unused `eg_adv_applicant_detail` and `eg_adv_address_detail` to `*_archive`. **Rollout order:** deploy `upyog-configs` (`rainmaker-ads-reports.yml` + `advertisement-service-persister.yml`) before deploying `advertisement-service`.
- **Backfill Controller (`BookingBackfillController`)**: Added `/booking/v1/_backfill` (with `adv.backfill.enabled`, `batchSize` defaulting to `500` up to `adv.backfill.max.batch.size`, `lastBookingId` cursor, and `EMPLOYEE` role check) and `/booking/v1/_backfill/count` (`remainingNullCount`, also gated by `adv.backfill.enabled`).
- **Search Split**: Added summary `/booking/v1/_search` and renamed full detail search to `/booking/v1/_detailsearch`.

## [2026-12-02] - Citizen Identity & Address Migration (`egov-user`)

### Added
- **Flyway Migration (`V20261201171800__adv_add_user_uuid_and_address_id.sql`)**:
  - Added `user_uuid`, `address_id`, and `created_by_type` columns to `eg_adv_booking_detail` and `eg_adv_booking_detail_audit`.
  - Added indexes `idx_adv_booking_user_uuid` and `idx_adv_booking_address_id`.
  - Aligned `eg_adv_cart_detail_audit.location` and `face_area` column lengths to `VARCHAR(64)`.
- **Self-Contained `egov-user` Integration (`org.upyog.adv.user.*`)**:
  - Added `AddressV2`, `AddressRequest`, `AddressResponse`, and `AddressSearchRequest` DTOs.
  - Added `UserAddressMapper` to map between `egov-user` DTOs and `advertisement-service` models.
  - Added `UserIdentityResolutionService` using `ServiceRequestRepository` and `UserUtil` for `userUuid` / `addressId` resolution, flag-controlled `_createnovalidate` and `/address/_create`, `mobileNumber`/`applicantName` pre-search, and response enrichment.
- **Unit Tests**: Added `UserIdentityResolutionServiceTest` (6 tests).

### Changed
- **Models**: Added `userUuid`, `addressId`, and `createdByType` to `BookingDetail`; added `userUuids` to `AdvertisementSearchCriteria`.
- **Configuration**: Added `egov.user.address.create.path`, `egov.user.address.search.path`, `egov.user.auto.create`, and `egov.user.address.auto.create` to `BookingConfiguration` and `application.properties`.
- **Persister & Queries**: Updated `advertisement-service-persister.yml` to persist `user_uuid`, `address_id`, and `created_by_type` on `eg_adv_booking_detail` (removing `eg_adv_applicant_detail` and `eg_adv_address_detail` inserts); updated `AdvertisementBookingQueryBuilder` and `BookingDetailRowmapper`.
- **Service & Notifications**: Updated `BookingServiceImpl`, `EnrichmentService`, `BookingValidator`, and `ADVNotificationService` to resolve/enrich citizen and address data from `egov-user` and remove `ADVEncryptionService` calls on `ApplicantDetail`.
