import { queryTemplate } from "../../common/queryTemplate";
import { GCServices } from "../../services/elements/GC";

/**
 * Loads the fee estimate rows for one garbage bill.
 *
 * @param {object} params
 * @param {string} params.tenantId ULB tenant id
 * @param {string} params.applicationNo garbage application number
 * @param {string} params.billNo bill number from payment history
 * @param {object} config react-query config, including `enabled`
 * @returns {object} query result whose `data.estimate` contains label and value rows
 */
const useGCFeeEstimate = ({ tenantId, applicationNo, billNo }, config) => {
  return queryTemplate({
    queryKey: ["GC_FEE_ESTIMATE", tenantId, applicationNo, billNo],
    queryFn: () => GCServices.estimate({}, tenantId, { applicationNo, billNo }),
    config,
  });
};

export default useGCFeeEstimate;
