import { queryTemplate } from "../common/queryTemplate";
import ThemeService from "../services/elements/Theme";
import { ThemeTypes } from "../enums/Theme";

/**
 * Custom React Query hook to fetch and apply dynamic theme configurations from MDMS API
 * (`/mdms-v2/v1/config/_search`) with automatic fallback to `tailwind.theme.json`.
 *
 * Call it without arguments: tenant and theme type are derived here (state tenant, and the
 * `employee` route segment), so callers need not repeat that logic.
 *
 * @param {Object} [params={}] - Optional overrides
 * @param {string} [params.tenantId] - Specific tenantId (defaults to active stateId)
 * @param {string} [params.themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE (auto-detected from path)
 * @param {string} [params.themeId] - Optional theme record ID (defaults to `?themeId=` query param for preview)
 * @param {Object} [config={}] - React Query configuration options
 * @returns {Object} React Query hook response object
 */
const useThemeConfig = (params = {}, config = {}) => {
  const tenantId = params?.tenantId || Digit.ULBService.getStateId();
  const themeType =
    params?.themeType ||
    (typeof window !== "undefined" && window.location.pathname.includes("employee")
      ? ThemeTypes.EMPLOYEE
      : ThemeTypes.CITIZEN);
  // Read optional themeId from URL query string (used when Workbench opens a preview tab)
  const themeId =
    params?.themeId ||
    (typeof window !== "undefined" ? new URLSearchParams(window.location.search).get("themeId") || undefined : undefined);

  return queryTemplate({
    queryKey: ["THEME_CONFIG", tenantId, themeType, themeId].filter(Boolean),
    queryFn: () => ThemeService.getTheme({ tenantId, themeType, themeId }),
    config,
  });
};

export default useThemeConfig;
