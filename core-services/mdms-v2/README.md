# Master Data Management service

Master Data Management Service is a core service that is made available on the DIGIT platform.  It encapsulates the functionality surrounding Master Data Management.  The service fetches Master Data pertaining to different modules. The functionality is exposed via REST API.

### DB UML Diagram

- NA

### Service Dependencies
- NA

### Swagger API Contract

Please refer to the  below Swagger API contarct for MDMS service to understand the structure of APIs and to have visualization of all internal APIs.
http://editor.swagger.io/?url=https://raw.githubusercontent.com/egovernments/egov-services/master/docs/mdms/contract/v1-0-0.yml#!/


## Service Details

The MDM service reads the data from a set of JSON files from a pre-specified location. It can either be an online location (readable JSON files from online) or offline (JSON files stored in local memory). The JSON files should conform to a  prescribed format. The data is stored in a map and tenantID of the file serves as a key. 
Once the data is stored in the map the same can be retrieved by making an API request to the MDM service. Filters can be applied in the request to retrieve data based on the existing fields of JSON.

#### Master data management files check in location and details -

1. Data folder parallel to docs (https://github.com/egovernments/egov-mdms-data/tree/master/data/pb). 
2. Under data folder there will be a folder `<state>` which is a state specific master folder.
3. Under `<state>` folder there will `<tenant>` folders where ulb specific master data will be checked in. for example `pb.testing`
4. Each module will have one file each for statewise and ulb wise master data. Keep the file name as module name itself.

### Sample Config

Each master has three key parameters `tenantId`, `moduleName`, `masterName`. A sample master would look like below

```json
{
  "tenantId": "pb",
  "moduleName": "common-masters",
  "OwnerType": [
    {
      "code": "FREEDOMFIGHTER",
      "active": true
    },
    {
      "code": "WIDOW",
      "active": true
    },
    {
      "code": "HANDICAPPED",
      "active": true
    }
  ]
}
```
Suppose there are huge data to be store in one config file, the data can be store in seperate files. And these seperated config file data can be use under one master name, if `isMergeAllowed`
flag is `true` in [mdms-masters-config.json](https://raw.githubusercontent.com/egovernments/punjab-mdms-data/UAT/mdms-masters-config.json)
### API Details

`BasePath` /mdms/v1/[API endpoint]

##### Method
a) `POST /_search`

This method fetches a list of masters for a specified module and tenantId.
- `MDMSCriteriaReq (mdms request)` : Request Info + MdmsCriteria — Details of module and master which need to be searched using MDMS.

- `MdmsCriteria`

    | Input Field                               | Description                                                       | Mandatory  |   Data Type      |
    | ----------------------------------------- | ------------------------------------------------------------------| -----------|------------------|
    | `tenantId`                                | Unique id for a tenant.                                           | Yes        | String           |
    | `moduleDetails`                           | module for which master data is required                          | Yes        | String           |

- `MdmsResponse`  Response Info + Mdms

- `Mdms`

    | Input Field                               | Description                                                       | Mandatory  |   Data Type      |
    | ----------------------------------------- | ------------------------------------------------------------------| -----------|------------------|
    | `mdms`                                    | Array of modules                                                  | Yes        | String           |

### Kafka Consumers

- NA

### Kafka Producers

- NA

- ## MDMS Enhancements

### Schema Search Enhancements

Schema search API has been enhanced with additional capabilities:

- Added `isGetAllCodes` flag to support fetching all codes from schema masters.
- Added `totalMasters` parameter to provide total master count information in schema search response.

### Schema Delete API

Added API support for deleting schema definitions from MDMS.

Delete flow:
1. Validates tenant and schema details.
2. Deletes schema definition data.
3. Publishes persistence events through Kafka.

### MDMS Data and Schema Delete Support

Added generic delete support for MDMS entities.

Supported operations:
- Schema definition deletion
- MDMS data deletion

### Generic Configuration Management

The generic configuration API manages themes, forms and other MDMS configuration types.
New clients should use `/mdms-v2/v1/config`; `/mdms-v2/v1/theme-config` remains available
temporarily for existing theme clients and preserves its legacy response shape.

Supported endpoints are `POST /_create`, `POST /_update`, `POST /_search` and
`POST /_action`. Publish and update operations use the `CONFIG` workflow business
service. Workflow actions are accepted only for records in `PENDING` state. Direct
`ACTIVATE`, `DEPLOY`, `SET_DEFAULT` and `DEACTIVATE` actions require `CONFIG_ADMIN`;
`DEACTIVATE` is supported for deployed `FORM` configurations.
Approval and rejection status changes are persisted synchronously after the
workflow transition, so a subsequent deploy does not wait for the persister.

Search supports tenant, type, optional `id` (`themeId` is also accepted), environment,
theme type, workflow business service, module, status and active-state filters, with
`offset` and `limit` paging. When supplied, `id` selects only that record within the
tenant and type. An exact ID searches across all environments when `environment` is omitted;
an explicitly supplied `environment` is honored.
Without an ID, the environment defaults to `PROD`, except for explicit `DRAFT`, `PENDING`
and `APPROVED` listings, which span environments when omitted. Active theme lookups
without an ID default to `PROD`. Status is optional. Results
default to 100 and the maximum page size is 500. Callers without `CONFIG_ADMIN` only
see `DEPLOYED` configurations, except that authenticated callers can preview an unpublished
theme by exact ID from an allowed browser origin regardless of its creator. Without an ID,
explicit `DRAFT`, `PENDING` and `APPROVED` statuses list all matching themes in the selected tenant/type
across environments; an explicit environment narrows that list. `DRAFT` listings without an ID
are limited to the authenticated creator unless the caller has `CONFIG_ADMIN`; `PENDING` and
`APPROVED` listings are visible to authenticated callers from an allowed origin. Other unpublished
status listings without an ID are creator-only. `CONFIG_ADMIN` can list unpublished configurations
and search them by status. Ownerless legacy records are not included in creator-only listings.
The shared model also accepts `themeId` as an input alias on create, update, action and search.

Example search body (omit `id` to search all eligible configurations in the scope):

```json
{"config":{"tenantId":"pg","themeType":"CITIZEN","configType":"THEME","id":"a730f7c6-ebe0-402a-91b1-4d324ae86d07","isActive":true}}
```

For a pending preview, omit `isActive` and optionally send `"status":"PENDING"`.
For ID-based preview searches, `environment` is optional; if supplied, it must match the record.
The backend supports preview searches by exact theme ID. Frontend consumers can
use `/upyog-ui/employee?themeId=<saved-id>` or the citizen route; the URL handling
and tab-only preview behavior are frontend responsibilities. The Workbench
`UPYOG_EMPLOYEE_URL` global config supplies the employee base URL.
Set `CONFIG_THEME_PREVIEW_ALLOWED_ORIGINS` (comma-separated HTTP(S) origins) in the
MDMS deployment to override `config.theme.preview.allowed-origins`. The default
allows `http://localhost` on any port (including `127.0.0.1` and HTTPS), and the
exact origin `https://niuatt.niua.in`; production is intentionally excluded.
`Origin` or `Referer` is checked when supplied for non-admin preview requests; a valid
token also permits direct API clients that omit those headers. Do not put production URLs
in this list. The optional `THEME_ENVIRONMENT` frontend setting can
select a specific environment; set it to `UAT` for UAT deployments. Without it, active
theme searches default to `PROD`.

#### Deployment dependencies

Before deploying MDMS v2:

1. Apply `V20261130100000__create_generic_config_tables.sql` and
   `V20261228120000__add_generic_config_audit_configid.sql` and
   `V20261228130000__backfill_generic_config_audit_configid.sql`. These upgrade older
   schemas and backfill audit rows even if the column migration was already applied.
2. Ensure the `CONFIG` workflow business service and its transitions exist.
3. Configure the MDMS `/v1/config` actions and `CONFIG_ADMIN` role-actions.
   Set `EGOV_USER_HOST` to the egov-user base URL when it differs from `http://egov-user:8080`.
   Unpublished theme access requires a valid access token; MDMS verifies it through `/user/_details`.
4. Deploy the matching `mdms-persister.yml` topic mappings for configuration
   creation and draft updates with the service.
5. Keep the legacy theme topic mappings while old service instances are draining.

### Audit Support

Generic configuration audit records retain the source configuration id. Synchronous
approval, rejection, activation, deactivation, deployment and default changes also
write audit snapshots.
