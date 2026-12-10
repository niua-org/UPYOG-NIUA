/**
 * ==============================================================================
 * THEME SERVICE & DYNAMIC RUNTIME THEMING
 * ==============================================================================
 *
 * Manages runtime theming from the MDMS Theme API
 * (`/mdms-v2/v1/theme-config/_search`) with fallback to `tailwind.theme.json`.
 * ==============================================================================
 */

import { Request } from "../atoms/Utils/Request";
import Urls from "../atoms/urls";
import { ThemeTypes, ThemeStatus } from "../../enums/Theme";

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
  console.log('getThemeExtend function calling :-' ,themeData)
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

export const ThemeService = {
  getDefaultTheme: () => defaultTheme,

  /**
   * Applies a theme. Only a theme that came from MDMS (`cache: true`) is cached; the bundled
   * default is never cached, so a failed request cannot overwrite a tenant's cached theme.
   */
  applyTheme: (themeData, { tenantId, themeType, cache = false } = {}) => {
    const extend = getThemeExtend(themeData) || defaultTheme.config.theme.extend;
    applyThemeExtend(extend);
    if (cache) cacheTheme(tenantId || getCurrentTenantId(), themeType || getCurrentThemeType(), extend);
    return extend;
  },

  applyCachedTheme: () => {
    const extend = readCachedTheme(getCurrentTenantId(), getCurrentThemeType());
    if (extend) applyThemeExtend(extend);
    return !!extend;
  },

  getTheme: async ({ tenantId, themeType, status = ThemeStatus.DEFAULT } = {}) => {
    try {
      const resolvedThemeType =
        themeType ||
        (typeof window !== "undefined" && window.location.pathname.includes("employee")
          ? ThemeTypes.EMPLOYEE
          : ThemeTypes.CITIZEN);

      const payload = {
        config: {
          tenantId: tenantId || Digit.ULBService.getStateId(),
          themeType: resolvedThemeType,
          configType: "THEME",
          environment: "UAT",
          isActive: true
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
      console.log('getTheme api Response :-' ,response); //remove this console after testing
      const extend = getThemeExtend(response);
      if (extend) {
        ThemeService.applyTheme(response, { tenantId: payload.config.tenantId, themeType: resolvedThemeType, cache: true });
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
