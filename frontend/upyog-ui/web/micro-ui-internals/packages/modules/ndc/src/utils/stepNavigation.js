/**
 * Mapping from numeric stepper indices to NDC step sub-route segments.
 */
export const STEP_ROUTES = {
  1: "application-details",
  2: "documents",
  3: "summary",
};

/**
 * Reverse mapping from NDC step sub-route segments to numeric stepper indices.
 */
export const ROUTE_TO_STEP = {
  "application-details": 1,
  documents: 2,
  summary: 3,
};

/**
 * Parses the current URL pathname into the flow base path, active step sub-route,
 * and corresponding 1-based step number.
 *
 * @param {string} pathname - Current `location.pathname` string.
 * @returns {{ basePath: string, stepRoute: string|null, stepNumber: number }} Parsed route metadata.
 */
export const getRouteInfo = (pathname) => {
  const safePath = pathname || "";
  const match = safePath.match(/^(.*?)\/(application-details|documents|summary)\/?$/);
  if (match) {
    return {
      basePath: match[1],
      stepRoute: match[2],
      stepNumber: ROUTE_TO_STEP[match[2]] || 1,
    };
  }
  return {
    basePath: safePath.replace(/\/+$/, ""),
    stepRoute: null,
    stepNumber: 1,
  };
};

/**
 * Extracts the NDC application number from `/new-application/:id` or `/create/:id`
 * URLs (preserving any prefix before `NDC-` per custom `egov-idgen` formats),
 * while avoiding false positives from non-application trailing route segments.
 *
 * @param {string} pathname - Current `location.pathname` string.
 * @returns {string|null} Extracted application number if present and valid; otherwise `null`.
 */
export const getApplicationNumber = (pathname) => {
  const cleaned = (pathname || "").replace(/\/(application-details|documents|summary)\/?$/, "");
  const match = cleaned.match(/\/(?:new-application|create)\/([^/]+)$/);
  if (!match) return null;

  const candidate = decodeURIComponent(match[1]);
  return /^(?:[A-Za-z0-9_-]*NDC-[A-Za-z0-9_-]+|(?=.*\d)[A-Za-z0-9_-]+)$/.test(candidate) ? candidate : null;
};

/**
 * Updates the active NDC step in Redux and navigates to the corresponding step sub-route.
 *
 * @param {number} targetStep - Target stepper index (`1`, `2`, or `3`).
 * @param {Object} options - Navigation dependencies.
 * @param {string} options.basePath - Base path excluding the step sub-route.
 * @param {Function} options.dispatch - Redux dispatch function.
 * @param {Function} options.navigate - Navigation helper from `Digit.Hooks.useCustomNavigate`.
 * @param {Function} options.setNDCStep - Redux action creator for setting the active step.
 * @returns {void}
 */
export const navigateToStep = (targetStep, { basePath, dispatch, navigate, setNDCStep }) => {
  const nextRoute = STEP_ROUTES[targetStep] || "application-details";
  dispatch(setNDCStep(targetStep));
  navigate(`${basePath}/${nextRoute}`);
};
