import { queryTemplate } from "../../common/queryTemplate";
import { useQueryClient } from "../../common/queryClientTemplate";

const usePTRSearch = ({ tenantId, filters, auth, searchedFrom = "", detail = false }, config = {}) => {
  const client = useQueryClient();

  const args = tenantId ? { tenantId, filters, auth } : { filters, auth };

  const defaultSelect = (data) => {
    if (data.PetRegistrationApplications.length > 0) data.PetRegistrationApplications[0].owners = data.PetRegistrationApplications[0].owners || [];
    return data;
  };

  const { isLoading, error, data, isSuccess, isError } = queryTemplate({ queryKey: ["ptrSearchList", tenantId, filters, auth, detail, config], queryFn: () => detail ? Digit.PTRService.detailSearch(args) : Digit.PTRService.search(args), select: defaultSelect, config });

  return { isLoading, error, data, isSuccess, isError, revalidate: () => client.invalidateQueries({ queryKey: ["ptrSearchList", tenantId, filters, auth, detail] }) };
};

export default usePTRSearch;
