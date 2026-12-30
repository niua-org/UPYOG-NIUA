
All notable changes to this module will be documented in this file.

## 2026-12-14

- Load and cache localization messages per module (`locale:tenant:module`) to bound heap use during search.
- **Breaking:** `module` is a required request parameter on `GET /messages` and `POST /messages/v1/_search`, and required in `messageSearchCriteria` for `POST /messages/v2/_search`. A missing or blank value returns HTTP 400 with `Errors[0].code = MODULE_REQUIRED` (missing `module` also sets `params: ["module"]`). Comma-separated module lists are trimmed (for example `"a, b"`).
- Search validation error codes centralized in `LocalizationConstants` (no API behaviour change).
- Removed cross-module search by code only (added in 1.1.1); callers must supply the module(s) to search.
- Search validates module list size and name length; over-limit requests return `TOO_MANY_MODULES` or `INVALID_MODULE` (limits configurable via `egov.localization.search.max-modules` and `egov.localization.search.max-module-name-length`; the limits have no code defaults and must be set in `application.properties`).
- Redis cache bust uses prefix matching on hash fields so tenant ids such as `pb` do not clear `pbx` entries.

## 1.1.4 - 2023-02-06
- Transition from 1.1.4-beta version to 1.1.4 version

## 1.1.4-beta - 2022-09-20
- Upgraded spring-boot-starter-parent to 2.2.13 and spring beans to 5.2.20.RELEASE

## 1.1.3 - 2022-01-13
- Updated to log4j2 version 2.17.1

## 1.1.2 - 2021-05-11

- Added html and size valiations on input

## 1.1.1 - 2021-03-17

- Enabled localisation message search across all module based on localisation codes.

## 1.1.0 - 2020-06-22

- Added typescript definition generation plugin
- Upgraded to `tracer:2.0.0-SNAPSHOT`
- Upgraded to spring boot `2.2.6-RELEASE`
- Removed `start.sh` and `Dockerfile`
- Localisation based on code provided in the body in V2 API

## 1.0.0

- Base version
