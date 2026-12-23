import { queryTemplate } from "../../common/queryTemplate";
import { useQueryClient } from "@tanstack/react-query";

/**
 * Fetches E-Waste applications using React Query.
 *
 * @param {Object} params - Hook parameters.
 * @param {string} [params.tenantId] - Tenant identifier to include in the request.
 * @param {Object} params.filters - Search filters (e.g. `{ requestId }`, `{ mobileNumber }`, pagination).
 * @param {boolean} [params.auth] - Whether the request requires authentication.
 * @param {boolean} [params.isDetailSearch=false] - Set to `true` on application detail pages to call
 *   `/_detailsearch` (returns full decrypted detail fields); leave `false` for list/search pages (`/_search`).
 * @param {Object} [config={}] - React Query configuration options.
 * @returns {Object} Query result with an additional `revalidate()` helper.
 */
const useEWSearch = (
  { tenantId, filters, auth, isDetailSearch = false },
  config = {}
) => {
  const client = useQueryClient();

  const args = tenantId
    ? { tenantId, filters, auth }
    : { filters, auth };

  const queryKey = [
    "EW_SEARCH",
    isDetailSearch,
    tenantId,
    JSON.stringify(filters),
    auth,
  ];

  const queryFn = () =>
    isDetailSearch
      ? Digit.EwService.detailSearch(args)
      : Digit.EwService.search(args);

  const select = (data) => {
    if (data?.EwasteApplication?.length > 0) {
      data.EwasteApplication[0] =
        data.EwasteApplication[0] || [];
    }
    return data;
  };

  const query = queryTemplate({
    queryKey,
    queryFn,
    select,
    config,
  });

  return {
    ...query,
    revalidate: () =>
      client.invalidateQueries({ queryKey }),
  };
};

export default useEWSearch;