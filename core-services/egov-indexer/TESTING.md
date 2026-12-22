# egov-indexer tests

Unit tests live in `src/test/java` and use JUnit 5, Mockito, and AssertJ. They do not start a full Spring Boot application context. External systems (Elasticsearch, Kafka, MDMS, HTTP enrichment) are mocked.

## Run unit tests and coverage gate

Use **Java 17** (`JAVA_HOME` pointing at OpenJDK 17). From `core-services/egov-indexer`:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
mvn clean verify
```

This runs the full Surefire suite, generates the JaCoCo report, and enforces **100% line and branch** coverage on the full module (only inner classes `**/*$*.class` are excluded from instrumentation).

## Offline controller contract tests (in-module)

`IndexerControllerTest` uses standalone MockMvc against `IndexerController` (no gateway, no Kafka broker). It covers `/{topic}/_index`, `/_reindex`, and `/_legacyindex` success and Kafka failure paths.

## Executable JAR check (packaging)

Spring Boot repackages the main artifact as `target/egov-indexer-<version>.jar` (no classifier). After `mvn package`:

```bash
unzip -p target/egov-indexer-*.jar META-INF/MANIFEST.MF | grep -E 'Main-Class|Start-Class'
java -jar target/egov-indexer-*.jar --version 2>&1 || true
```

A full process start requires indexer YAML paths and Kafka/ES endpoints from `application.properties`; use CI or a deployment stack for end-to-end smoke. Post-deploy HTTP checks remain in standalone `core-services/core-smoke-tests` (`-Psmoke`).

## API contract

REST shapes and error codes are documented in `core-services/docs/indexer-contract.yml` (server prefix `/egov-indexer/index-operations` on the gateway; controller mapping `/index-operations`).