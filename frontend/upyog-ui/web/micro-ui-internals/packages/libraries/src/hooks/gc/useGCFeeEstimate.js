import { queryTemplate } from "../../common/queryTemplate";
import { GCServices } from "../../services/elements/GC";

const useGCFeeEstimate = ({ tenantId, applicationNo, billNo }, config) => {
  return queryTemplate({
    queryKey: ["GC_FEE_ESTIMATE", tenantId, applicationNo, billNo],
    queryFn: () => GCServices.estimate({}, tenantId, { applicationNo, billNo }),
    config,
  });
};

export default useGCFeeEstimate;
