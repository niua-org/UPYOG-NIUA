# egov-workflow-v2 tests

Unit tests use JUnit 5, Mockito (`MockitoExtension`), and AssertJ. They do not start Spring Boot and they do not call the network.

`mvn test` runs Surefire on `*Test` and skips `*IT`. `mvn verify` runs the JaCoCo check (bundle line ≥ 73%, branch ≥ 57%, excluding `web.models` and `config`). See `SONAR_EXCEPTIONS.md` for Sonar/JaCoCo notes.

Offline smoke (no `BASE_URL`): in this module run tests tagged `offline` (see `src/test/java/org/egov/wf/smoke/EgovWorkflowV2OfflineSmokeTest.java`). Live smoke still requires `-Psmoke` and gateway credentials in `core-services/core-smoke-tests`.

Integration tests are deferred because this service is not bootable here without Postgres, Kafka, and MDMS.
