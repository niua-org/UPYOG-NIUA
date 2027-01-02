# egov-pg-service — testing and coverage

## Requirements

- Java **17** (`JAVA_HOME` pointing at a JDK 17 install)
- Maven 3.x

## Commands

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd core-services/egov-pg-service

# Unit tests (and smoke test class), single JVM fork
mvn clean test -DforkCount=1

# Module smoke only (mocked HTTP; no Postgres/Kafka/gateways)
mvn clean test -DforkCount=1 -Dtest=EgovPgApiSmokeTest

# Tests + JaCoCo report + bundle coverage gate
mvn clean verify -DforkCount=1
```

Report: `target/site/jacoco/index.html`

Use **one Maven process at a time** on shared agents. Parallel `mvn` runs against the same module can corrupt `target/classes`.

The TypeScript declaration generator runs at **`prepare-package`** (after tests), so `verify` does not depend on it during compilation.

## JaCoCo policy

`pom.xml` enforces **per-class** minimums (`element` **CLASS**) for line and branch coverage:

| Counter | Property | Gate |
|---------|----------|------|
| Line    | `jacoco.line.coverage.ratio` (default **1.0**)   | 100% per class |
| Branch  | `jacoco.branch.coverage.ratio` (default **1.0**) | 100% per class |

`org.egov.pg.Main` is included in the JaCoCo class gate (`MainTest` mocks `SpringApplication.run`).

Latest `mvn clean verify -DforkCount=1`: **1148** tests, all coverage checks met (module line **100%**, branch **100%**, including `Main`).

## Coverage gaps (intentional / hard to test in E2E)

JaCoCo enforces **100% per class** on all production types. These areas still need real integrations or merchant sandboxes for full confidence beyond unit coverage:

- **`org.egov.pg.Main`** — bootstrap is covered via `MainTest` (mocked `SpringApplication.run`); no full Spring context in unit tests.
- **Lombok-generated `equals` / `hashCode` branches** on large collection DTOs — covered by reflective/parameterized tests for JaCoCo; edge cases in production graphs may still differ.
- **Paytm gateway** — paths that call Paytm checksum libraries and live redirect URLs without a full merchant sandbox.
- **NTT / Atom crypto** (`AtomEncryption`, `AuthEncryption`, `Hex`, `NttdataUtils`) — provider-specific cipher branches and failure modes; critical paths have unit tests with fixed vectors.
- **Quartz reconciliation jobs** — scheduling and end-to-end reconciliation against a real DB/Kafka stack.
- **Redirect / gateway callbacks** — some redirect query-parameter branches are covered via `RedirectControllerTest` and smoke tests; full gateway POST callbacks need E2E.

## Smoke / E2E

Runnable locally: see `core-services/core-smoke-tests/egov-pg-service/README.md`.

Full E2E needs Postgres, Kafka, user/collection/idgen services, and configured PG merchant secrets.