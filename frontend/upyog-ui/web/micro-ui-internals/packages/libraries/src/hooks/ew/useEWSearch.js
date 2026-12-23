import { queryTemplate } from "../../common/queryTemplate";
import { useQueryClient } from "@tanstack/react-query";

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