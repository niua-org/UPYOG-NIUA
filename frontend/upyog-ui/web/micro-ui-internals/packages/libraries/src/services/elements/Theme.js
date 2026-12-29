/**
 * ==============================================================================
 * THEME SERVICE & DYNAMIC RUNTIME THEMING
 * ==============================================================================
 *
 * Manages runtime theming from the MDMS config API
 * (`/mdms-v2/v1/config/_search`, `configType: "THEME"`) with fallback to the bundled
 * default theme (`tailwind.theme.json` + `tailwind.theme.static.mjs`).
 *
 * SIDE EFFECT ON IMPORT: this module calls `ThemeService.applyCachedTheme()` when it is
 * first imported, so the tenant's last theme is on `:root` before React renders (no flash
 * of the default theme). Every consumer of `Digit.ThemeService` therefore triggers it.
 *
 * Optional globalConfigs:
 *   THEME_ENVIRONMENT  MDMS environment to search (e.g. "UAT"). When not set, the field is
 *                      omitted and mdms-v2 uses its default environment (PROD).
 * ==============================================================================
 */

import { Request } from "../atoms/Utils/Request";
import { Storage } from "../atoms/Utils/Storage";
import Urls from "../atoms/urls";
import { ThemeTypes } from "../../enums/Theme";

// Temporary fallback until dynamic theme configurations are fully available from MDMS API across all environments.
// Once MDMS Theme API is deployed everywhere, this local JSON import can be replaced with API-only data.
import defaultTheme from "../../../../../../tailwind.theme.json";
import {
  extractThemeCssVariables,
  resolveColorMixVars,
  supportsColorMix,
} from "../../../../../../tailwind.theme.tokens.mjs";

export { extractThemeCssVariables };

/**
 * Extracts the `extend` design tokens from MDMS response or theme JSON.
 *
 * @param {Object} themeData - Raw response from MDMS API or theme JSON
 * @returns {Object|null} The `extend` configuration object
 */
export const getThemeExtend = (themeData) => {
  const configs = themeData?.Configs || themeData?.themeConfigs;
  const data = Array.isArray(configs) ? configs[0] : themeData;
  return data?.config?.theme?.extend || null;
};

/**
 * Injects extracted CSS variables onto `document.documentElement.style` (:root).
 *
 * @param {Object} extend - Theme extend object containing colors, spacing, etc.
 */
export const applyThemeExtend = (extend) => {
  const root = typeof document !== "undefined" ? document.documentElement : null;
  if (!root || !extend) return;

  const baseVariables = extractThemeCssVariables(defaultTheme.config.theme.extend);

  // Derived tokens (tints, shades, focus ...) are computed from primary.main by the stylesheet.
  // Older tenant records pin them to fixed hex values, which would stop them following
  // primary.main, so they are ignored here.
  const isDerived = (name) => /var\(--primary-main\)|color-mix\(/.test(baseVariables[name] || "");
  let cssVariables = Object.fromEntries(
    Object.entries(extractThemeCssVariables(extend)).filter(([name]) => !isDerived(name))
  );

  if (!supportsColorMix()) {
    // No color-mix(): compute derived tokens from the tenant's primary.main ourselves.
    // Defaults are merged in so tokens the tenant did not send still resolve.
    const merged = { ...baseVariables, ...cssVariables };
    cssVariables = { ...merged, ...resolveColorMixVars(merged) };
  }
  for (const [name, value] of Object.entries(cssVariables)) {
    root.style.setProperty(name, value);
  }
};

const THEME_CACHE_KEY_PREFIX = "upyog.theme.";

const getCurrentThemeType = () =>
  typeof window !== "undefined" && window.location.pathname.includes("employee") ? ThemeTypes.EMPLOYEE : ThemeTypes.CITIZEN;

// Same source as Digit.ULBService.getStateId(), read directly because this also runs at import time.
const getCurrentTenantId = () => (typeof window !== "undefined" ? window.globalConfigs?.getConfig?.("STATE_LEVEL_TENANT_ID") : undefined);

/**
 * MDMS environment to search for themes, from the `THEME_ENVIRONMENT` globalConfig.
 *
 * @returns {string|undefined} The environment, or undefined so mdms-v2 applies its default (PROD)
 */
const getThemeEnvironment = () =>
  typeof window !== "undefined" ? window.globalConfigs?.getConfig?.("THEME_ENVIRONMENT") || undefined : undefined;

const PREVIEW_STORAGE_KEY = "THEME_PREVIEW";

/**
 * Remembers `?themeId=` for this browser tab, with the theme type of the page it was opened on, so the
 * preview survives login redirects and in-app navigation. It ends on logout or when the tab is closed.
 */
const rememberPreviewFromUrl = () => {
  if (typeof window === "undefined") return;
  const themeId = new URLSearchParams(window.location.search).get("themeId");
  if (themeId) Storage.set(PREVIEW_STORAGE_KEY, { themeId, themeType: getCurrentThemeType() });
};

/**
 * Theme being previewed in this tab. It is sent whoever is logged in; mdms-v2 decides who may see it.
 *
 * @param {string} [themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE; defaults to the current route
 * @returns {string|undefined} The theme id, or undefined when this is not a preview of that theme type
 */
export const getPreviewThemeId = (themeType = getCurrentThemeType()) => {
  if (typeof window === "undefined") return undefined;
  const preview = Storage.get(PREVIEW_STORAGE_KEY);
  return preview?.themeType === themeType ? preview.themeId : undefined;
};

/** Calls the MDMS THEME search. Previews skip the request cache so a refresh always reads the latest record. */
const searchTheme = (criteria, useCache) =>
  Request({
    url: Urls.ThemeConfig,
    data: { config: { configType: "THEME", ...criteria } },
    method: "POST",
    userService: true,
    auth: true,
    useCache,
  });

const getCacheKey = (tenantId, themeType) => `${THEME_CACHE_KEY_PREFIX}${tenantId || "default"}.${themeType}`;

/**
 * Last applied theme is cached per tenant and theme type so the next page load can paint with it
 * immediately, instead of showing the bundled default until the MDMS call returns.
 * Failures (private mode, quota) are ignored: the cache is only a first-paint hint.
 */
const cacheTheme = (tenantId, themeType, extend) => {
  try {
    window.localStorage.setItem(getCacheKey(tenantId, themeType), JSON.stringify(extend));
  } catch (e) {}
};

const readCachedTheme = (tenantId, themeType) => {
  try {
    return JSON.parse(window.localStorage.getItem(getCacheKey(tenantId, themeType)));
  } catch (e) {
    return null;
  }
};

/**
 * Runtime theme service. Used through `Digit.ThemeService` and the `useThemeConfig` hook.
 *
 * @namespace ThemeService
 */
export const ThemeService = {
  /**
   * The bundled default theme (`tailwind.theme.json`), used when MDMS has no theme or fails.
   *
   * @returns {Object} The default theme record (`{ config: { theme: { extend } } }`)
   */
  getDefaultTheme: () => defaultTheme,

  /**
   * Applies a theme to `:root`. Only a theme that came from MDMS (`cache: true`) is cached; the
   * bundled default is never cached, so a failed request cannot overwrite a tenant's cached theme.
   *
   * @param {Object} themeData - MDMS search response, a theme record, or the bundled default
   * @param {Object} [options]
   * @param {string} [options.tenantId] - Tenant the theme belongs to (cache key); defaults to the state tenant
   * @param {string} [options.themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE; defaults to the current route
   * @param {boolean} [options.cache=false] - Store the theme for first paint on the next load
   * @returns {Object} The `extend` tokens that were applied
   */
  applyTheme: (themeData, { tenantId, themeType, cache = false } = {}) => {
    const extend = getThemeExtend(themeData) || defaultTheme.config.theme.extend;
    applyThemeExtend(extend);
    if (cache) cacheTheme(tenantId || getCurrentTenantId(), themeType || getCurrentThemeType(), extend);
    return extend;
  },

  /**
   * Applies the theme cached for the current tenant and theme type, if there is one. Also runs once
   * when this module is imported, so the first paint already uses the tenant's last theme.
   *
   * @returns {boolean} True when a cached theme was found and applied
   */
  applyCachedTheme: () => {
    const extend = readCachedTheme(getCurrentTenantId(), getCurrentThemeType());
    if (extend) applyThemeExtend(extend);
    return !!extend;
  },

  /** Theme id being previewed in this tab, if any. See `getPreviewThemeId`. */
  getPreviewThemeId,

  /**
   * Fetches and applies the theme for the page. Never throws. Order:
   *   1. Preview: the theme with `themeId`, whatever its approval status. Never cached.
   *   2. The tenant's approved, active theme from MDMS.
   *   3. The bundled default theme (or the cached theme when the request itself failed).
   *
   * @param {Object} [params]
   * @param {string} [params.tenantId] - Tenant to search; defaults to `Digit.ULBService.getStateId()`
   * @param {string} [params.themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE; defaults to the current route
   * @param {string} [params.themeId] - Theme record to preview; defaults to the tab's preview theme
   * @returns {Promise<Object>} The MDMS response when a theme was applied, otherwise the bundled default
   */
  getTheme: async ({ tenantId, themeType = getCurrentThemeType(), themeId = getPreviewThemeId(themeType) } = {}) => {
    const resolvedTenantId = tenantId || Digit.ULBService.getStateId();

    if (themeId) {
      try {
        const preview = await searchTheme({ tenantId: resolvedTenantId, themeType, themeId }, false);
        // An mdms-v2 without themeId support ignores it and returns some other theme, so check the id
        if (preview?.Configs?.[0]?.id === themeId && getThemeExtend(preview)) {
          ThemeService.applyTheme(preview);
          return preview;
        }
      } catch (error) {
        console.error("Theme preview failed, using the approved theme:", error);
      }
    }

    try {
      const response = await searchTheme(
        { tenantId: resolvedTenantId, themeType, environment: getThemeEnvironment(), isActive: true },
        true
      );
      if (getThemeExtend(response)) {
        ThemeService.applyTheme(response, { tenantId: resolvedTenantId, themeType, cache: true });
        return response;
      }

      ThemeService.applyTheme(defaultTheme);
      return defaultTheme;
    } catch (error) {
      // Request failed: keep the tenant's cached theme (already applied at import) if there is one.
      if (!ThemeService.applyCachedTheme()) ThemeService.applyTheme(defaultTheme);
      return defaultTheme;
    }
  },
};

// Runs at import time, before any login redirect can drop `?themeId=` from the URL.
rememberPreviewFromUrl();

// Runs at import time, before React renders, so cached tenant colours are in place on first paint.
ThemeService.applyCachedTheme();

export default ThemeService;
