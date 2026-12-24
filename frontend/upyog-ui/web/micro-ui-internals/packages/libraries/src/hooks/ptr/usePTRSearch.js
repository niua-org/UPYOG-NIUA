import { queryTemplate } from "../../common/queryTemplate";
import { useQueryClient } from "../../common/queryClientTemplate";

const usePTRSearch = ({ tenantId, filters, auth, isDetailSearch = false }, config = {}) => {
  const client = useQueryClient();

  const args = tenantId ? { tenantId, filters, auth } : { filters, auth };

  const defaultSelect = (data) => {
    if (data.PetRegistrationApplications.length > 0) data.PetRegistrationApplications[0].owners = data.PetRegistrationApplications[0].owners || [];
    return data;
  };

  const queryFn = () => isDetailSearch ? Digit.PTRService.detailSearch(args) : Digit.PTRService.search(args);

  const { isLoading, error, data, isSuccess } = queryTemplate({ queryKey: ["ptrSearchList", tenantId, filters, auth, isDetailSearch, config], queryFn, select: defaultSelect, config });

  return { isLoading, error, data, isSuccess, revalidate: () => client.invalidateQueries({ queryKey: ["ptrSearchList", tenantId, filters, auth] }) };
};

export default usePTRSearch;
