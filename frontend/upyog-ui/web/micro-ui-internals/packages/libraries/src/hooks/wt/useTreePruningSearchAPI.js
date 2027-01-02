import { queryTemplate } from "../../common/queryTemplate";
import { useQueryClient } from "../../common/queryClientTemplate";
/**
 * Custom hook for executing an water Tanker search using React Query.
 * 
 * This hook takes in tenant ID, filters, and authentication details to fetch
 * search results. It handles loading states and errors, and includes a
 * method to refetch data. The hook also allows for custom configurations 
 */
const useTreePruningSearchAPI = ({ tenantId, filters, auth, isDetailSearch = false }, config = {}) => {
  const client = useQueryClient();
  const args = tenantId ? { tenantId, filters, auth } : { filters, auth };

  const defaultSelect = (data) => {
    if (data.treePruningBookingDetails.length > 0) data.treePruningBookingDetails[0].bookingNo = data.treePruningBookingDetails[0].bookingNo || [];
    return data;
  };

  const queryFn = () => isDetailSearch ? Digit.TPService.detailSearch(args) : Digit.TPService.search(args);

  const { isLoading, error, data, isSuccess, refetch } = queryTemplate({ queryKey: ["tp_search_list_cache_key", tenantId, filters, auth, isDetailSearch, config], queryFn, select: defaultSelect, config });

  return { isLoading, error, data, isSuccess, refetch, revalidate: () => client.invalidateQueries({ queryKey: ["tp_search_list_cache_key", tenantId, filters, auth, isDetailSearch] }) };
};

export default useTreePruningSearchAPI;
