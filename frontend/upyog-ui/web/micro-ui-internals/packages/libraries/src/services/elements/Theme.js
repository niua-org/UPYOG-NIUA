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

/**
 * Checks whether the current user (or logged-in employee session on the same origin)
 * has the `CONFIG_ADMIN` role, so theme preview by `?themeId=` is restricted to admins.
 *
 * @returns {boolean} True when the user has `CONFIG_ADMIN` access
 */
const isConfigAdmin = () => {
  if (typeof window === "undefined") return false;
  if (window.Digit?.UserService?.hasAccess?.(["CONFIG_ADMIN"])) return true;
  try {
    const empInfo = JSON.parse(window.localStorage.getItem("Employee.user-info"));
    return Array.isArray(empInfo?.roles) && empInfo.roles.some((r) => r?.code === "CONFIG_ADMIN");
  } catch (e) {
    return false;
  }
};

/**
 * Reads an optional `themeId` from the current URL query string (`?themeId=...`)
 * only for `CONFIG_ADMIN` users previewing a theme from Workbench.
 *
 * @returns {string|undefined} The themeId for CONFIG_ADMIN users, otherwise undefined
 */
export const getThemeIdFromQuery = () => {
  if (typeof window === "undefined" || !isConfigAdmin()) return undefined;
  return new URLSearchParams(window.location.search).get("themeId") || undefined;
};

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

  /**
   * Fetches the tenant's THEME config from MDMS and applies it. Falls back to the cached theme
   * (request failed) or the bundled default (no theme / no cache). Never throws.
   *
   * @param {Object} [params]
   * @param {string} [params.tenantId] - Tenant to search; defaults to `Digit.ULBService.getStateId()`
   * @param {string} [params.themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE; defaults to the current route
   * @param {string} [params.themeId] - Optional theme record ID; defaults to `?themeId=` query param when previewing
   * @returns {Promise<Object>} The MDMS response when a theme was applied, otherwise the bundled default
   */
  getTheme: async ({ tenantId, themeType, themeId } = {}) => {
    try {
      const resolvedThemeType = themeType || getCurrentThemeType();
      const resolvedThemeId = themeId || getThemeIdFromQuery();

      const payload = {
        config: {
          tenantId: tenantId || Digit.ULBService.getStateId(),
          themeType: resolvedThemeType,
          configType: "THEME",
          environment: getThemeEnvironment(),
          // Include themeId only when provided (e.g., Workbench theme preview redirect)
          ...(resolvedThemeId && { themeId: resolvedThemeId }),
          isActive: true,
        },
      };

      const response = await Request({
        url: Urls.ThemeConfig,
        data: payload,
        method: "POST",
        userService: true,
        auth: true,
        useCache: true,
      });
      const extend = getThemeExtend(response);
      if (extend) {
        // Do not cache preview themes (when resolvedThemeId is set) in localStorage
        ThemeService.applyTheme(response, { tenantId: payload.config.tenantId, themeType: resolvedThemeType, cache: !resolvedThemeId });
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

// Runs at import time, before React renders, so cached tenant colours are in place on first paint.
ThemeService.applyCachedTheme();

export default ThemeService;
