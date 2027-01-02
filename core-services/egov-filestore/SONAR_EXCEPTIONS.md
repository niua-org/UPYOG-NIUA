# SonarQube / JaCoCo exceptions

All **108** issues from the SonarQube export `egov-filestore_662b.json` were addressed in code or tests. None remain open for this module.

## JaCoCo 100% line and branch coverage

`mvn clean verify` enforces **100%** line and **100%** branch coverage for the `egov-filestore` bundle (20 classes). Unit tests mock MinIO (`MinioClient`), Azure (`CloudBlobClient` / `CloudStorageAccount.parse`), and validators so the module runs fully offline—no live object storage is required.

See `target/site/jacoco/index.html` after each `mvn verify` for the measured report.

## MinIO client APIs

MinIO Java SDK 7.x documents `getObject(String, String, String)` and `getPresignedObjectUrl(Method, ...)` as deprecated. Production code uses `GetObjectArgs` / `GetPresignedObjectUrlArgs` builders where the SDK provides them; no Sonar suppressions were added for deprecated calls.

## Azure SAS policy dates (`java:S2143`)

`CloudFileMgrUtils.generateSASToken` computes expiry with `java.time.Instant` but must pass `java.util.Date` to `SharedAccessBlobPolicy.setSharedAccessStartTime` / `setSharedAccessExpiryTime` because the Microsoft Azure Storage Blob SDK has no `java.time` overloads. Conversion uses `Date.from(Instant…)` only at that boundary; behavior is unchanged.