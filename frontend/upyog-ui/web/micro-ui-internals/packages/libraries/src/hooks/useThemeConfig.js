import { queryTemplate } from "../common/queryTemplate";
import ThemeService, { getPreviewThemeId } from "../services/elements/Theme";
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
 * @param {string} [params.themeId] - Optional theme record ID (defaults to the theme previewed in this tab)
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
  // Set only in a tab opened with `?themeId=`
  const themeId = params?.themeId || getPreviewThemeId(themeType);
  // Access to a preview depends on the user, so fetch it again after login
  const previewUser = themeId && (Digit.UserService.getUser()?.info?.uuid || "anonymous");

  return queryTemplate({
    queryKey: ["THEME_CONFIG", tenantId, themeType, themeId, previewUser].filter(Boolean),
    queryFn: () => ThemeService.getTheme({ tenantId, themeType, themeId }),
    config,
  });
};

export default useThemeConfig;
