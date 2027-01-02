# Sonar exceptions (egov-user)

Issues intentionally not fixed because they would break the public JSON/API contract or require out-of-scope migrations.

| Rule | Location | Reason |
|------|----------|--------|
| java:S2143 | Date/Timestamp fields on domain, contracts, repositories | Persisted schema uses `java.util.Date`; migration to `java.time` is a separate change. |
| java:S116 / naming | `User.access_token`, `UserRequest.access_token` | Serialized JSON property names. |
| java:S116 | `Address.LastModifiedBy`, `Address.LastModifiedDate` | Legacy JSON/column naming. |
| java:S1700 | `Address.address`, `Otp.otp` | API field names. |
| java:S1845 | `Address.setFileStoreId` vs `setFilestoreId`, `UserRequest` alternate mobile getters | Dual aliases for backward-compatible deserialization. |
| java:S5804 | `SecureUser` constructor | Standard Spring `UsernameNotFoundException` on missing principal. |
| java:S6437 | OAuth / fixed OTP secrets in `application.properties` | Production sets `EGOV_USER_OAUTH_CLIENT_SECRET`, `CITIZEN_LOGIN_FIXED_OTP`, `FIXED_OTP_PASSWORD`; test profile uses non-production values. **Rotate** any legacy secrets still in git history. |
| java:S6863 | `CustomAuthenticationController` HTTP 200 on multi-account / introspection errors | OAuth/citizen contract returns status flags in JSON body; non-2xx would break existing clients. |
| java:S6437 | `AuthorizationServerConfiguration` / `SecurityConfig` OAuth client secret parameters | Values come only from `egov.oauth.client.secret` / `EGOV_USER_OAUTH_CLIENT_SECRET`, not literals in source. |

`pom.xml` sets `sonar.issue.ignore.multicriteria` for documented S5804/S6863/S1845 contract exceptions and excludes test `application.properties` from secret text analysis.

## JaCoCo (`pom.xml`)

The verify goal enforces **100% line and branch** on the **full module bundle** (no class/package instrumentation excludes). Remaining uncovered bytecode is tracked via `mvn clean test jacoco:report` and closed with Mockito-based unit tests (mock JDBC/Kafka/HTTP), documented in PR #27.