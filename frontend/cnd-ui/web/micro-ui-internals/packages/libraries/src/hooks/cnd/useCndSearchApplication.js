/**
 * Following hook is used to get data of applications from backend in CND module and returns the data in an object "SVDetail"
 */
import { useQueryClient } from "@tanstack/react-query";
import { queryTemplate } from "../../common/queryTemplate";


/**
 * Queries CND applications from `/_search` or `/_detailsearch`.
 *
 * @param {Object} params Search hook parameters.
 * @param {string} [params.tenantId] Tenant identifier.
 * @param {Object} [params.filters] Query parameters forwarded to the endpoint.
 * @param {boolean} [params.auth=true] Whether to attach auth and user-service headers.
 * @param {boolean} [params.isDetailSearch=false] When `true`, calls `/_detailsearch` instead of `/_search`.
 * @param {Object} [config={}] Optional React Query configuration object.
 * @returns {Object} React Query result extended with a `revalidate` helper.
 */
const useCndSearchApplication = ({ tenantId, filters, auth, isDetailSearch = false }, config = {}) => {
  const client = useQueryClient();
  const args = tenantId ? { tenantId, filters, auth } : { filters, auth };

  // Selects the data to be returned by the hook
  const queryKey = [
    "cndSearchList",
    tenantId,
    JSON.stringify(filters),
    JSON.stringify(auth),
    isDetailSearch
  ];

  const queryFn = () => (isDetailSearch ? Digit.CNDService.detailSearch(args) : Digit.CNDService.search(args));

  const select = (data) => {
    if (data.cndApplicationDetail.length > 0) {
      data.cndApplicationDetail[0].cndApplicationDetail = data.cndApplicationDetail[0].cndApplicationDetail || [];
    }
    return data;
  };

  const query = queryTemplate({
    queryKey,
    queryFn,
    select,
    config
  });

  return {
    ...query,
    revalidate: () => client.invalidateQueries({ queryKey })
  };
};

export default useCndSearchApplication;
