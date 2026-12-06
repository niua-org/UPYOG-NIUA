import { queryTemplate } from "../common/queryTemplate";
import ThemeService from "../services/elements/Theme";
import { ThemeTypes, ThemeStatus } from "../enums/Theme";

/**
 * Custom React Query hook to fetch and apply dynamic theme configurations from MDMS API
 * (`/mdms-v2/v1/theme-config/_search`) with automatic fallback to `tailwind.theme.json`.
 *
 * @param {Object} [params={}] - Query parameters
 * @param {string} [params.tenantId] - Specific tenantId (defaults to active stateId)
 * @param {string} [params.themeType] - ThemeTypes.CITIZEN or ThemeTypes.EMPLOYEE (auto-detected from path)
 * @param {string} [params.status=ThemeStatus.DEFAULT] - Theme status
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
  const status = params?.status || ThemeStatus.DEFAULT;

  return queryTemplate({
    queryKey: ["THEME_CONFIG", tenantId, themeType, status],
    queryFn: () => ThemeService.getTheme({ tenantId, themeType, status }),
    config,
  });
};

export default useThemeConfig;
