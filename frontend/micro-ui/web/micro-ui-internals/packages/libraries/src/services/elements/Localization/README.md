# Localization client (`Localization/service.js`)

Browser-side loader for egov-localization search. Used across Digit micro-UI apps via `LocalizationService.getLocale` and `changeLanguage`.

## API usage

Calls localization **search** with query param `module` set to a comma-separated list of module names still missing from the local persist cache. `module` is **required on the server** for any search that fetches new data; the client only calls the API when `newModules.length > 0`.

## Client caching behaviour

- Messages are stored per locale and module in persistent storage (`Locale.{locale}.{module}`).
- **`getLocale({ modules, locale, tenantId })`**
  - Trims and drops blank module names from `modules`.
  - When `modules` is **empty** (for example after `changeLanguage` when every module is already cached for the locale), loads **all modules already cached for that locale** into i18next and **does not** call the API.
  - When specific modules are passed, only those modules are fetched from the API if uncached; cached segments are merged into i18next without a network call.
- **`changeLanguage`** loads any global modules not yet present for the locale, then switches i18next; when nothing is left to fetch, it still reapplies cached messages for the locale.

Flow check: run `node service.flow.test.mjs` in this directory.