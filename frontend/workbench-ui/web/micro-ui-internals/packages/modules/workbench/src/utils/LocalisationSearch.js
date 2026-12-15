/** Builds localization search query params from the workbench search form. */
const manageLocParams = ({searchForm,params}) => {
  
  const updatedParams = {
    ...params,
    codes:searchForm?.codes,
    module:searchForm?.module?.value,
    locale:searchForm?.locale?.value
  }
  for (const key in updatedParams) {
    if (updatedParams.hasOwnProperty(key) && !updatedParams[key]) {
      delete updatedParams[key];
    }
  }
  return updatedParams
}

/** Calls localization search; requires a module in params. */
const LocalisationSearchUtil = async ({ url, params, body, plainAccessRequest,state } ) => {
  
  
  const CustomService = Digit.CustomService
  const updatedParams = manageLocParams({...state,params})
  if (!updatedParams.module) {
    throw new Error("Module is required for localization search");
  }
  const data = await CustomService.getResponse({ url, params:updatedParams, body, plainAccessRequest })

  const defaultData =
    updatedParams?.locale === "default"
      ? data
      : await CustomService.getResponse({ url, params:{...updatedParams,locale:"default"}, body, plainAccessRequest })

  const updatedData = Digit?.Customizations?.['commonUiConfig']?.['SearchLocalisationConfig']?.combineData({
    data,
    defaultData,
  })

  return updatedData
}

/** Workbench localization search API helper. */
export const LocalisationSearch = {
  /**
   * @param {{ url: string, params: object, body?: object, plainAccessRequest?: object, state: object }} args request context
   * @returns {Promise<*>} combined localization search response
   */
  fetchResults : async ({ url, params, body, plainAccessRequest,state }) => {

    try {
      const response = await LocalisationSearchUtil({ url, params, body, plainAccessRequest,state })
      return response
    } catch (error) {
      throw new Error(error?.response?.data?.Errors[0].message);
    }
  }
}