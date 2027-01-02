# Family service workflow notifications

This guide describes the interface-driven notification flow under `org.upyog.family.notification`, how to extend it in another microservice, and the configuration, MDMS, and localization setup for family workflow SMS, email, and in-app events.

## Architecture

```text
Kafka (family create/update)
  -> FamilyNotificationConsumer (adapter: topic + payload type)
  -> FamilyNotificationMapper (NotificationContextMapper<FamilyRequest>)
  -> DefaultNotificationOrchestrator
        -> IntersectingChannelPolicy (config flags ∩ MDMS Channel.channelList)
        -> LocalizationMessageTemplateSource (message codes)
        -> PlaceholderMessageRenderer
        -> SmsNotificationChannel | EmailNotificationChannel | UserEventNotificationChannel
        -> KafkaNotificationPublisher -> core notification / user-event topics
```

Generic components (`support`, `channel`, `policy`, `template`, `spi`) contain no family-specific logic. A new service reuses them by providing:

1. A `NotificationContextMapper<T>` implementation.
2. A thin Kafka consumer (or listener) that deserializes `T` and calls `mapper.map(event).ifPresent(orchestrator::notify)`.
3. Application properties (switches, topics, MDMS module codes, localization module/prefix).
4. MDMS `Channel.channelList` rows and localization message codes.

There is no `package-info.java` in this package: reuse and setup are documented here only (not required at runtime).

## Extension points

| Extension | Interface / class | Responsibility |
|-----------|-------------------|----------------|
| Event mapping | `spi.NotificationContextMapper<T>` | Build `NotificationContext` or return empty |
| Channel choice | `spi.ChannelPolicy` | `IntersectingChannelPolicy` is the default |
| Templates | `spi.MessageTemplateSource` | `LocalizationMessageTemplateSource` |
| Rendering | `spi.MessageRenderer` | `PlaceholderMessageRenderer` |
| Delivery | `spi.NotificationChannel` | SMS, email, user-event implementations |
| Coordination | `spi.NotificationOrchestrator` | `DefaultNotificationOrchestrator` |

Message codes are **not** hard-coded in Java: `{notification.localization.code.prefix}.{action}.{status}` for SMS and user events, with `.email` appended for email (action/status lowercased).

## Configuration keys

Properties live in `application.properties` unless noted. Override per environment where marked **env**.

| Property | Purpose | Override |
|----------|---------|----------|
| `notification.enabled` | Master switch | env |
| `notification.sms.enabled` | SMS channel flag | env |
| `notification.email.enabled` | Email channel flag | env |
| `notification.user.event.enabled` | In-app event channel flag | env |
| `notification.business.service` | Workflow business service / MDMS `businessService` | usually fixed |
| `notification.mdms.business.module` | MDMS `Channel.channelList` `module` match | usually fixed |
| `notification.mdms.channel.module` | MDMS module name (`Channel`) | usually fixed |
| `notification.mdms.channel.master` | MDMS master (`channelList`) | usually fixed |
| `notification.mdms.fallback.to.config` | Use config flags when MDMS master/module missing | env (set `false` after MDMS deploy) |
| `notification.mdms.channel.cache.ttl.millis` | MDMS channel list cache TTL | optional |
| `notification.localization.module` | Localization search module (`rainmaker-family` for UI) | env |
| `notification.localization.locale` | Default locale when `RequestInfo.msgId` has no locale | env |
| `notification.localization.code.prefix` | Code prefix (e.g. `FAMILY_NOTIFICATION`) | env |
| `notification.localization.cache.ttl.millis` | Localization cache TTL | optional |
| `notification.ui.host` | Portal base URL for links (no trailing slash required) | **env** |
| `notification.recipients` | `ALL_MEMBERS`, `HOF`, or `HOF_AND_APPLICANT` | env |
| `notification.log.tag` | Log prefix (default `[NOTIFICATION]`) | optional |
| `notification.email.default.subject` | Email subject when template has no `<h2>` | optional |
| `notification.event.type` / `event.name` / `event.postedBy` | User-event metadata | optional |
| `egov.usr.events.view.application.triggers` | Comma-separated statuses that get a view link | optional |
| `egov.usr.events.view.application.link` | Path template (`$familyId`, `$applicationNo`, `$tenantId`) | env |
| `egov.localization.host` | Localization service base URL | **env** |
| `kafka.topics.notification.sms` / `email` | Outbound Kafka topics | env |
| `egov.usr.events.create.topic` | User-event topic | env |
| `family.kafka.create.topic` / `family.kafka.update.topic` | Inbound family topics | env |
| `family.notification.consumer.group` | Consumer group | env |

**Deployment note:** There is no family-service Helm chart in UPYOG-DevOps-niuatt at present; set the **env** keys above in your runtime configuration for each environment. Do not rely on a production UI host in base properties.

## MDMS `Channel.channelList`

Channel selection is read only from MDMS (not from files in this service). Append rows for `family-service` to the state tenant master (see [upyog-mdms-data-niuatt#390](https://github.com/niua-org/upyog-mdms-data-niuatt/pull/390) and [`data/pg/Channel/ChannelList.json`](https://github.com/niua-org/upyog-mdms-data-niuatt/blob/niua-dev-3.0/data/pg/Channel/ChannelList.json)):

```json
{
  "businessService": "family-service",
  "module": "family-service",
  "action": "APPLY",
  "channelNames": ["SMS", "EMAIL", "EVENT"]
}
```

Repeat for `APPROVE` and `REJECT`. `module` must match `notification.mdms.business.module`; `businessService` must match `notification.business.service`.

When `notification.mdms.fallback.to.config=true` (temporary until MDMS rows exist), enabled config flags are used if the master or module is missing. When the module is present but an action has no row, **no** channels fire.

## Localization

- **Module:** `rainmaker-family` (same as the citizen UI module name).
- **Code pattern:** `FAMILY_NOTIFICATION.{action}.{status}` and `FAMILY_NOTIFICATION.{action}.{status}.email`.
- Seed payload: `src/main/resources/notification/family-localization-messages.json`.

### Upsert messages (idempotent)

Use `POST /localization/messages/v1/_upsert` so re-runs update existing codes.

**In cluster** (service DNS):

```bash
curl -sS -X POST 'http://egov-localization:8080/localization/messages/v1/_upsert' \
  -H 'Content-Type: application/json' \
  -d @municipal-services/upyog-family-service/src/main/resources/notification/family-localization-messages.json
```

Adjust the JSON body to match the API contract:

```json
{
  "RequestInfo": {
    "apiId": "Rainmaker",
    "ver": "1.0",
    "ts": 0,
    "action": "_upsert",
    "did": "1",
    "key": "",
    "msgId": "20170310130900|en_IN",
    "authToken": "<AUTH_TOKEN>"
  },
  "tenantId": "pg",
  "messages": [
    {
      "code": "FAMILY_NOTIFICATION.apply.pending_for_approval",
      "message": "Dear {APPLICANT_NAME}, family application {APPLICATION_NUMBER} has been submitted.",
      "module": "rainmaker-family",
      "locale": "en_IN"
    }
  ]
}
```

**Through API gateway** (SUPERUSER token placeholder):

```bash
curl -sS -X POST 'https://<API_GATEWAY_HOST>/localization/messages/v1/_upsert' \
  -H 'Content-Type: application/json' \
  -H 'auth-token: <AUTH_TOKEN>' \
  -d '{ ... same body as above ... }'
```

Never commit real tokens. Include `hi_IN` (and other locale) rows in the same `messages` array when seeding.

## Citizen view link

Configure the summary path once with `egov.usr.events.view.application.link` (default `upyog-ui/citizen/family/family-summary/$familyId`, matching UI `FAMILY_SUMMARY`). The same property drives:

- in-app user-event view URLs (`NotificationUiLinks`); and
- the `{PORTAL_LINK}` placeholder in SMS/email templates (`NotificationPortalLinks`).

Supported tokens in the property value: `$familyId`, `$applicationNo`, `$tenantId`, `$businessService`. `$mobile` is not substituted.

## Approved family certificate link

When `applicationStatus` is **APPROVED**, `FamilyNotificationMapper` sets `{CERTIFICATE_URL}` from `familyCertificateId` on the family event:

- if the value is already an `http` or `https` URL, it is used as-is;
- otherwise it is treated as an egov-filestore id and resolved via `egov.filestore.host` + `egov.filestore.url.path` (same lookup as document validation).

If the certificate id is missing or lookup fails, `{CERTIFICATE_URL}` is empty. Seed approve SMS/email templates in localization with `{CERTIFICATE_URL}` (see `src/main/resources/notification/family-localization-messages.json`).

## Recipient placeholders (citizens and employees)

Localization templates may use `{RECIPIENT_NAME}` or the legacy `{APPLICANT_NAME}` for the person receiving the message. The value is the egov-user profile name when known. If the name is missing, citizens default to **Citizen** and employees (workflow assignees or an employee actor on the transition) default to **User** — employees are never labelled Citizen. `{EMPLOYEE_NAME}` is substituted only for employee recipients.

`FamilyNotificationMapper` adds:

- active family members per `notification.recipients`;
- workflow `assignes` UUIDs as employees (enriched via egov-user);
- when `notification.recipients=HOF_AND_APPLICANT` and the actor is `EMPLOYEE`, the actor UUID if not already listed.

## Security behaviour

- Notifications are sent only when `applicationStatus` is set on the persisted family (workflow transition), not when the client supplies a workflow action alone.
- For members with `userUuid`, SMS/email use **egov-user** profile name and mobile from `UserClient`, not client-supplied member fields.
- HTML email bodies escape substituted placeholder values; template markup is unchanged.