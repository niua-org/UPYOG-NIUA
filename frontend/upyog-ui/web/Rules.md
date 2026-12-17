# UPYOG – AI Rules (READ THIS FIRST, BEFORE EVERY TASK)
> Shivank - NUDM

This file is for AI assistants (Claude, Copilot, Cursor, etc.). Read it fully before starting any task and follow every rule. If a rule conflicts with the user's instruction, ask the user instead of assuming.

> NOTE: The paths below follow the standard UPYOG structure. Verify them against the actual repo and update where they differ.

---

## 1. Project Overview

- UPYOG is an urban governance platform. The frontend is a **React monorepo** with multiple micro-frontend **modules** (PT, TL, WS, CHB, CnD, Family, etc.).
- The backend is a set of Spring Boot microservices; the frontend talks to them over REST APIs.
- The platform is deployed across multiple cities/tenants, so always handle **tenantId** carefully.

---

## 2. Golden Rules (Always Follow)

1. **All code must follow the UPYOG standard.** Do not invent new patterns. Look at an existing similar module/component first and match its style.
2. **Read before you write.** Read the related files before making any change (see sections 3, 4 and 5).
3. **Keep changes minimal.** Change only what the task asks for. No unrelated refactoring, formatting or renaming.
4. **Reuse existing components.** Create a new component only when no existing one fits.
5. **No hardcoded strings.** All UI text / labels must come from localization (`t("KEY")`).
6. **No hardcoded URLs / tenantId / city names.** Use config, globalConfigs or `Digit.ULBService`.
7. **Do not assume.** If an API response shape, field name or business rule is unclear, ask the user.

---

## 3. Understand the Folder Structure (Explore Before Every Task)

Typical structure (`frontend/micro-ui/web/micro-ui-internals/packages/`):

| Folder | What it is |
|---|---|
| `modules/<ModuleName>/` | An individual module (pages, components, config, hooks) |
| `react-components/` | **Our custom React Components library** (shared UI components) |
| `libraries/` | Core library: services, hooks, utils, `Request.js`, the `Digit` global object |
| `css/` | Shared styles |

### Rules
- Before building any UI, **explore `react-components/src`**. Components like Button, Card, TextInput, Dropdown, FormComposer, Table and Modal already exist, so reuse them.
- Read each component's **props, defaults and existing usages** (grep for them) before using it.
- If a component does not exist and could be used across modules, build it in `react-components`. If it is specific to one module, build it in that module's `components/` folder.
- Export new components from the relevant `index.js` or `Module.js`, and register them with `Digit.ComponentRegistryService` if the module's pattern requires it.

---

## 4. Understand the Libraries Folder

- `libraries/` is the core of UPYOG. It provides the `Digit.*` global (`Digit.Hooks`, `Digit.Utils`, `Digit.ULBService`, `Digit.UserService`, `Digit.CustomService`, etc.).
- Before writing any utility, service or hook, **check whether it already exists** (`libraries/src/utils`, `libraries/src/services`, `libraries/src/hooks`).
- Never create duplicate utilities.

---

## 5. Hooks Rules

1. **Create new hooks inside `libraries`**, not inside a module, unless the user explicitly says otherwise.
2. **Read `Request.js` before writing any hook** (`libraries/src/services/atoms/Utils/Request.js`). All API calls go through it (auth token, tenantId, headers and error handling are handled there).
3. **Never** use raw `fetch` / `axios`. Always use `Request`, `Digit.CustomService` or the existing service wrappers.
4. Use the **React Query** pattern (`useQuery` / `useMutation`) exactly as existing hooks do.
5. Export/register the hook properly under `Digit.Hooks` (`libraries/src/hooks/index.js`).
6. Add a JSDoc comment above the hook: what it does, params, return value.
7. Naming convention: `use<Module><Action>` (e.g. `useFamilySearch`, `useCHBCreate`).

```js
/**
 * useExampleSearch
 * Purpose: <what this hook does>
 * Params: { tenantId, filters, config }
 * Returns: react-query result ({ data, isLoading, error, refetch })
 */
```

---

## 6. When Creating a New Component

Right **after the imports**, add a brief comment explaining what the component does and how to use it.

```jsx
import React from "react";
import { Card, TextInput } from "@egovernments/digit-ui-react-components";

/*
 * ComponentName
 * What: One or two lines on what this component does.
 * How to use:
 *   <ComponentName tenantId={tenantId} onSubmit={handleSubmit} />
 * Props:
 *   - tenantId (string, required): current tenant
 *   - onSubmit (func, required): called on submit
 */

const ComponentName = ({ tenantId, onSubmit }) => {
  // ...
};

export default ComponentName;
```

Also:
- Use functional components and hooks (no class components).
- Destructure props and handle defaults.
- Use the existing `Loader` component for loading states.
- Always handle error and empty states.

---

## 7. Coding Standards

- **Language:** JavaScript (React functional components). Match the style of the file you are editing.
- **Naming:** Components `PascalCase`, hooks `useCamelCase`, variables/functions `camelCase`, constants `UPPER_SNAKE_CASE`.
- **Localization:** `const { t } = useTranslation();` and `t("MODULE_FIELD_LABEL")`. Give the user the list of any new localization keys so they can be added.
- **Forms:** Use the existing `FormComposer` / config-driven pattern wherever applicable.
- **State:** `useState` for local state; React Query or the module's existing pattern for shared/server state.
- **Null safety:** Always use optional chaining (`?.`) and fallbacks on API data.
- **Console logs:** Do not commit `console.log`.
- **Clean up** unused imports and variables.
- **Responsiveness:** Check both mobile and desktop layouts.
- **Styling:** Use existing CSS classes/shared styles; keep inline styles to a minimum.

---

## 8. API Integration Rules

- Follow the **backend contract** for endpoints and payload structure; never guess field names.
- Get `tenantId` via `Digit.ULBService.getCurrentTenantId()` or the module's standard approach.
- `RequestInfo` is handled by `Request.js`; do not build it manually unless required.
- Show success/error feedback through the existing `Toast` / alert pattern.
- Keep payload builders (e.g. `utils/payloads.js`) in a separate file; do not write them inline in components.

---

## 9. Task Workflow (Follow This Order Every Time)

1. Understand the task. Ask if anything is unclear.
2. Explore the related module, existing similar features, `react-components` and `libraries`.
3. State a short plan (which files will change).
4. Write minimal, standard-compliant code.
5. New component: add the `/* */` comment after imports. New hook: add JSDoc.
6. In the final answer, list the files changed/created, any new localization keys, and any manual steps left (registration, config, MDMS).

---

## 10. Do NOT

- Use raw `fetch` / `axios` calls.
- Modify existing `libraries` or `react-components` code without telling the user.
- Add new npm packages without the user's permission.
- Hardcode text, tenantId, URLs, secrets or tokens.
- Make formatting or refactor changes in unrelated files.
- Duplicate an existing component without reading it first.

---

## 11. Final Checklist (Before Submitting)

- [ ] Reused existing components/hooks where possible?
- [ ] New component has the `/* */` comment right after imports?
- [ ] New hook lives in `libraries` and follows the `Request.js` pattern?
- [ ] All user-facing text goes through `t()`?
- [ ] No hardcoded tenantId / URLs?
- [ ] Loading, error and empty states handled?
- [ ] Unused code and `console.log` removed?

---

_Keep this file updated whenever a new UPYOG convention is introduced._