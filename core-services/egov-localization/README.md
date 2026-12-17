
# Localisation Service

This service provides localisation capacity to the UPYOG application.

### DB UML Diagram



### Service Dependencies

- PostgreSQL (message storage)
- Redis (raw and computed per-module message cache)

### Swagger API Contract

Contract file in this module: [src/main/resources/egov-localization-contract.yml](src/main/resources/egov-localization-contract.yml)

Copy used by platform docs: [core-services/docs/localisation-contract.yml](../docs/localisation-contract.yml)

Swagger editor (legacy public URL in repo history): `https://editor.swagger.io/` — import the YAML above.

Service context path: `/localization` (for example `GET /localization/messages`).

## Service Details

Localisation stores messages in Postgres and caches them in Redis. Search loads **one module at a time** so heap use stays bounded by module size rather than the full catalog.

### Caching

Redis uses two hashes:

| Hash key | Field format | Contents |
|----------|----------------|----------|
| `messages` | `{locale}:{tenantId}:{module}` | Raw rows read from Postgres for that locale, tenant, and module |
| `computedMessages` | `{locale}:{tenantId}:{module}` (and legacy `{locale}:{tenantId}`) | Tenant-hierarchy merged list used for search responses |

**Cache eviction**

- **Create / update / delete** for a locale and tenant busts:
  - **Raw** `messages` fields for that **exact** tenant only (`{locale}:{tenant}:*`), not child city tenants (for example updating `pb` does not drop `pb.amritsar:*` raw rows).
  - **Computed** `computedMessages` for that tenant and **descendant** tenants (prefix match on `{locale}:{tenant}.`).
- **`POST /messages/cache-bust`** clears both hashes entirely.
- Bust matching uses `locale:tenant` plus `:` or `.` suffix rules so `en_IN:pb` does not match `en_IN:pbx`.

After deploying per-module caching, run **`POST /localization/messages/cache-bust`** once all pods are upgraded so stale keys are removed.

### Configuration

| Property | Value in application.properties | Purpose |
|----------|----------------------------------|---------|
| `egov.localization.search.max-modules` | `25` | Maximum comma-separated module names per search request |
| `egov.localization.search.max-module-name-length` | `255` | Maximum length of each module name after trimming |

### Search API behaviour

**`module` is required** on:

- `GET /messages` — required query parameter
- `POST /messages/v1/_search` — required query parameter
- `POST /messages/v2/_search` — required in `messageSearchCriteria.module`

`module` is a **comma-separated** list; each segment is trimmed and empty segments are ignored (for example `rainmaker-common, rainmaker-pt`).

A **missing** `module` on GET/v1 (omitted from the query string) is rejected by Spring before the controller runs; `CustomControllerAdvice` maps that case to `Errors[0].code = MODULE_REQUIRED` with `params: ["module"]`. A **blank** value (`module=` or only commas/whitespace) is rejected in `MessageController.searchMessages` / `MessageService.validateAndParseModules` with the same code. Other missing required parameters (for example `locale`) keep the tracer’s standard missing-parameter error (empty `code`, parameter name in `params`).

Optional `codes` filter limits results to the given message codes within the requested modules.

Search error codes and messages are defined in `org.egov.constants.LocalizationConstants`.

**Search validation errors** (HTTP 400, tracer `Errors[]` body):

| Code | When |
|------|------|
| `MODULE_REQUIRED` | `module` missing, blank, or only commas/whitespace |
| `TOO_MANY_MODULES` | More than `egov.localization.search.max-modules` modules after parsing |
| `INVALID_MODULE` | Any module name longer than `egov.localization.search.max-module-name-length` |

Persistence errors such as `DUPLICATE_RECORDS` remain `CustomException` responses formatted by the tracer module.

**Breaking change:** Module-less search by code across the whole catalog (1.1.1) is removed; callers must pass the module(s) that own the codes.

### API Details

Localisation can be created with values of key, module and tenantid to which the value belongs to. The keys are unique across the modules within a tenantid.


### Kafka Consumers

### Kafka Producers