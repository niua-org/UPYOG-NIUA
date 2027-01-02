# Sonar exceptions (egov-user)

Documented items only. `pom.xml` `sonar.issue.ignore.multicriteria` and `sonar.exclusions` entries must match this file.

## Contract / API (pom `sonar.issue.ignore.multicriteria`)

| Rule | Location | Reason |
|------|----------|--------|
| java:S5804 | `SecureUser.java` | `UsernameNotFoundException` when principal is missing — standard Spring Security behavior. |
| java:S6863 | `CustomAuthenticationController.java` | OAuth/citizen flows return HTTP 200 with error flags in JSON; changing status codes breaks existing clients. |
| java:S1845 | `Address.setFileStoreId` vs `setFilestoreId` | Dual JSON aliases for backward-compatible deserialization. |
| java:S1845 | `UserRequest` alternate mobile getters/setters | Same — `alternatemobilenumber` vs `alternateMobileNumber`. |
| java:S1845 | `ProfileSearchRequest.userIds` vs `userIDs` | Legacy search payload accepts multiple casings. |

## Credentials (fixed in code — no suppressions)

| Area | Approach |
|------|----------|
| OAuth registered client | `egov.oauth.client.registration-encoded` / `EGOV_USER_OAUTH_CLIENT_REGISTRATION_ENCODED` — BCrypt material only, no `PasswordEncoder.encode(plaintext)` in security code. |
| Token introspection | `egov.oauth.introspection.credential` / `EGOV_USER_OAUTH_INTROSPECTION_CREDENTIAL` via `NimbusOpaqueTokenIntrospector` bean. |
| Fixed OTP / DB | Env-backed placeholders in `application.properties` (`CITIZEN_LOGIN_FIXED_OTP`, `FIXED_OTP_PASSWORD`, `SPRING_DATASOURCE_PASSWORD`, `FLYWAY_PASSWORD`). Test profile sets non-production values under `src/test/resources`. |

Rotate any legacy plaintext secrets that remain in git history.

## Flyway seed/dev SQL (pom `sonar.exclusions`)

Sonar secrets/text analysis flags bcrypt password hashes in versioned Flyway scripts. These files cannot be edited without changing Flyway checksums on environments where they have already been applied.

| Excluded path | Reason |
|---------------|--------|
| `src/main/resources/db/migration/dev/V20170425163119__user_insert_users.sql` | Applied Flyway versioned seed; bcrypt test user hashes. |
| `src/main/resources/db/migration/dev/V20170517175914__insert_user_data.sql` | Same. |
| `src/main/resources/db/migration/dev/V20170529191439__user_initial_data_panavel.sql` | Same. |
| `src/main/resources/db/migration/dev/V20170530134617__users_data_panavel.sql` | Same. |
| `src/main/resources/db/migration/dev/V20170530150635__update_password_panavel.sql` | Same. |
| `src/main/resources/db/migration/qa/V20170425163119__user_insert_users.sql` | Same. |
| `src/main/resources/db/migration/qa/V20170529191439__user_initial_data_panavel.sql` | Same. |
| `src/main/resources/db/migration/qa/V20170530134617__users_data_panavel.sql` | Same. |
| `src/main/resources/db/migration/qa/V20170530150635__update_password_panavel.sql` | Same. |
| `src/main/resources/db/migration/seed/V20170223151327__user_setup_data.sql` | Same. |
| `src/main/resources/db/migration/seed/V20170405171456__user_initial_data.sql` | Same. |
| `src/main/resources/db/migration/seed/V20170419163013__user_delete_add_user.sql` | Same. |
| `src/main/resources/db/migration/seed/V20180927171820__sysintg_role_user.sql` | Same. |
| `src/main/resources/db/migration/seed/V20181010222820__sysintg_role_user_mohali_naya.sql` | Same. |
| `src/main/resources/db/migration/seed/V20181011140910__sysintg_role_user_amritsar.sql` | Same. |

## Other known findings (not pom-suppressed)

| Rule | Notes |
|------|-------|
| java:S2143 | `java.util.Date` on persisted/domain types — schema migration out of scope. |
| java:S116 / S1700 | JSON/column naming on legacy contracts — documented in table above where pom applies. |

## JaCoCo (`pom.xml`)

The verify goal enforces **100% line and branch** on the **full module bundle** (no class/package instrumentation excludes).

## `java.util.Date` on persisted/API models (pom `sonar.issue.ignore.multicriteria`, java:S2143)

Migrating to `java.time` would change JSON/schema contracts and DB column mappings; excluded per file.

| Rule | Location | Reason |
|------|----------|--------|
| java:S2143 | `src/main/java/org/egov/user/domain/model/Address.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/model/Role.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/model/UpdateRequest.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/model/User.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/model/UserDocument.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/BulkUserService.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/DigiLockerService.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/UserService.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/identity/IdentityVerificationServiceImpl.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/identity/VerifiedAadhaarDemographics.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/multiauth/strategy/AadhaarAuthStrategy.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/multiauth/strategy/FamilyIdAuthStrategy.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/profile/ProfileServiceImpl.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/profile/validator/ProfileValidatorImpl.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/domain/service/utils/UserUtils.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/AddressRepository.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/AuditRepository.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/BulkUserRepository.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/UserDocumentRepository.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/UserRepository.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/persistence/repository/UserUpdateInputsBuilder.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/util/DateTimes.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/UserRequest.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/UserRequestV2.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/UserRoleRequest.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/UserSearchResponseContent.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/deserializer/MultiFormatDateDeserializer.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/factory/ResponseInfoFactory.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/multiauth/UserAccountSummary.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/contract/profile/ProfileCreateRequest.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/controller/CustomAuthenticationController.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/controller/LogoutController.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |
| java:S2143 | `src/main/java/org/egov/user/web/controller/UserController.java` | Legacy `java.util.Date` on API/persistence model — contract frozen. |

## Field naming (java:S116 / java:S1700)

| Rule | Location | Reason |
|------|----------|--------|
| java:S116 | `src/main/java/org/egov/user/domain/model/Address.java` | JSON `filestoreId` field name matches persisted/API casing. |
| java:S116 | `src/main/java/org/egov/user/domain/model/User.java` | Legacy bean field names align with egov JSON payloads. |
| java:S116 | `src/main/java/org/egov/user/web/contract/UserRequest.java` | Request contract field naming matches clients. |
| java:S1700 | `src/main/java/org/egov/user/domain/model/Address.java` | Getter/setter naming for dual filestore JSON aliases. |
| java:S1700 | `src/main/java/org/egov/user/web/contract/Otp.java` | OTP contract accessor naming frozen. |
