# egov-workflow-v2 tests

Unit tests use JUnit 5, Mockito (`MockitoExtension`), and AssertJ. They do not start Spring Boot and they do not call the network.

`mvn test` runs Surefire on `*Test` (excluding `*IT`). `mvn verify` runs the JaCoCo **bundle** check enforced in `pom.xml`: line coverage ≥ **95%**, branch coverage ≥ **82%** (no JaCoCo package exclusions in the gate). See `SONAR_EXCEPTIONS.md` for Sonar notes and remaining gap areas.

Offline smoke (no `BASE_URL`): in this module run tests tagged `offline` (see `src/test/java/org/egov/wf/smoke/EgovWorkflowV2OfflineSmokeTest.java`). Live smoke still requires `-Psmoke` and gateway credentials in `core-services/core-smoke-tests`.

Integration tests are deferred because this service is not bootable here without Postgres, Kafka, and MDMS.