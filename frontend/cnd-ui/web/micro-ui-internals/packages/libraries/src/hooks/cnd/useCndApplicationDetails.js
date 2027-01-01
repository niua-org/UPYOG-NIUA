/** 
* Hook to structure the data of applicationDetails page for a single application
* Uses the CNDSearch service where the data is structured and returned here
*
* @param {function} t - Translation function for internationalization
* @param {string} tenantId - The tenant identifier for the application
* @param {string} applicationNumber - The unique identifier for the application
* @param {object} config - Optional configuration object for react-query
* @param {string} userType - The type of user accessing the application details
* @param {object} args - Additional arguments to pass to the search function
* @returns {object} - React query result object containing application data
*/

import { queryTemplate } from "../../common/queryTemplate";
import { CNDSearch } from "../../services/molecules/CND/Search";

/**
 * Hook to fetch and structure CND application details via the `/_detailsearch` endpoint.
 *
 * @param {Function} t Translation function for internationalization.
 * @param {string} tenantId Tenant identifier for the application.
 * @param {string} applicationNumber Unique application number to fetch.
 * @param {Object} [config={}] Optional configuration object for React Query.
 * @param {string} [userType] User type accessing the application details.
 * @param {Object} [args] Additional query arguments forwarded to the search request.
 * @returns {Object} React Query result object containing `applicationData` and `applicationDetails`.
 */
const useCndApplicationDetails = (t, tenantId, applicationNumber, config = {}, userType, args) => {
  const queryKey = [
    "APPLICATION_SEARCH",
    "CND_SEARCH",
    applicationNumber,
    userType,
    JSON.stringify(args)
  ];

  const queryFn = () =>
    CNDSearch.applicationDetails(t, tenantId, applicationNumber, userType, args);

  const select = (data) => {
    let applicationDetails = data.applicationDetails.map((obj) => {
      return obj;
    });

    return {
      applicationData: data,
      applicationDetails
    };
  };

  return queryTemplate({
    queryKey,
    queryFn,
    select,
    config
  });
};

export default useCndApplicationDetails;