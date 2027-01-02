# egov-pg-service smoke tests

This repository did not previously include a `core-smoke-tests` module. Smoke coverage for payment gateway APIs lives in the service module:

## Runnable on this VM (mocked, no Kafka/Postgres/gateways)

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd core-services/egov-pg-service
mvn test -Dtest=EgovPgApiSmokeTest
```

**Result:** exercises `POST /gateway/v1/_search`, `POST /transaction/v1/_create` (validation path), and `POST /transaction/v1/_redirect` via standalone `MockMvc` with mocked `TransactionService` / `GatewayService` (no Spring application context).

## Full end-to-end smoke (requires live environment)

These need a running stack (Postgres, Kafka, user/collection/idgen services, configured PG secrets):

- `POST /pg-service/transaction/v1/_create` — initiate payment
- `POST /pg-service/transaction/v1/_search` — search transactions
- `POST|GET /pg-service/transaction/v1/_update` — gateway callback
- `POST /pg-service/gateway/v1/_search` — active gateways
- `POST /pg-service/refund/v1/_create` — initiate refund

Not executed in CI/cloud agent VMs without that infrastructure.