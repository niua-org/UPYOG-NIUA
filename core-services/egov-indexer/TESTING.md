# egov-indexer tests

Unit tests live in `src/test/java` and use JUnit 5, Mockito, and AssertJ. They do not start a Spring application context. External systems (Elasticsearch, Kafka, MDMS, HTTP enrichment) are mocked.

## Run unit tests and coverage gate

Use **Java 17** (`JAVA_HOME` pointing at OpenJDK 17). From `core-services/egov-indexer`:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
mvn clean verify
```

This runs **274** unit tests (Surefire), generates the JaCoCo report, and enforces **100% line and branch** coverage on the instrumented bundle (see `SONAR_EXCEPTIONS.md` for excludes).

Decorator and contract coverage lives under `src/test/java/org/egov/infra/indexer/custom/**` and `web/contract/WebContractModelTest.java`; those packages are excluded from the enforcement bundle but exercised by unit tests.

## Offline MockMvc smoke tests (core-smoke-tests)

Install the indexer artifact, then run the offline smoke group from `core-services/core-smoke-tests`:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd core-services/egov-indexer && mvn -q install -DskipTests
cd ../core-smoke-tests
mvn test -DskipTests=false -Dsurefire.groups=egov-indexer-offline -Dsurefire.excludedGroups=smoke
```

**4** MockMvc tests in `EgovIndexerOfflineSmokeTest` cover `_index`, `_reindex`, and `_legacyindex` without a live UPYOG gateway or stack.

## API contract

REST shapes and error codes are documented in `core-services/docs/indexer-contract.yml` (server prefix `/egov-indexer/index-operations` on the gateway; controller mapping `/index-operations`).