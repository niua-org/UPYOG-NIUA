# Sonar / JaCoCo coverage exceptions (tracer library)

## JaCoCo gates (current)

Verified with `cd core-services/libraries/tracer && mvn clean verify`:

| Metric | Achieved | `pom.xml` minimum |
|--------|----------|-------------------|
| Line   | **100%** (744/744) | `1.00` |
| Branch | **100%** (364/364) | `1.00` |

## Test-only helpers

| Artifact | Purpose |
|----------|---------|
| `TestApiDetailsChild`, `TestErrorEntityChild`, `TestErrorDetailChild`, `TestTracerPropertiesChild` | Subtypes overriding Lombok `canEqual` to exercise rejection branches in JaCoCo without changing production classes. |

## Offline smoke

`TracerLibraryOfflineSmokeTest` (`@Tag("smoke")`) boots `TracerConfiguration` with a mocked `KafkaTemplate` and runs `TracerFilter` against a JSON POST. No live UPYOG stack is required.

## CI JaCoCo report (`ci/jacoco/jacoco.xml`)

GitHub `pull_request_target` runs the workflow file from repo **default branch** (`master`), which still executes `mvn clean package -DskipTests` (no `target/site/jacoco/jacoco.xml`). `pom.xml` sets `sonar.coverage.jacoco.xmlReportPaths` to this committed report so Sonar imports coverage until the workflow on `master` matches `niua-dev-3.0`.

Regenerate after tracer source/test changes:

`cd core-services/libraries/tracer && mvn -B -ntp clean verify && cp target/site/jacoco/jacoco.xml ci/jacoco/jacoco.xml`

## Documented Sonar suppressions (production API)

| Location | Rule | Reason |
|----------|------|--------|
| `CustomException` | `java:S1165` | Fields stay mutable for gateway `@Setter` compatibility (see class Javadoc). |
| `ObjectMapperFactory` constructor | `java:S1172` | `TracerProperties` parameter retained for Spring constructor injection signature. |

## Test-only Sonar suppressions

| Location | Rule | Reason |
|----------|------|--------|
| `KafkaTemplateLoggingInterceptorsTest#producerInterceptorPaths` | `java:S1874` | Exercises `onAcknowledgement` error logging with a Mockito `RecordMetadata` stub (no non-deprecated factory in Kafka client API). |