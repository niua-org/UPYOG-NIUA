import Urls from "../atoms/urls";
import { Request, ServiceRequest } from "../atoms/Utils/Request";

/**
 * All the Endpoints calls and Function called by Profile & Family is Added Heres
 */

export const FamilyService = {
  validateAadhaar: (details) =>
    ServiceRequest({
      url: Urls.loginV2.validateAadhaar,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  addFamilyMember: (details) =>
    ServiceRequest({
      url: Urls.profile.addFamilyMember,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Verifies the Aadhaar OTP provided by the citizen.
   * @param {Object} details - Verification payload containing RequestInfo, referenceId/txnId, otp, tenantId, etc.
   * @returns {Promise<Object>} API response containing verification status and citizen demographics.
   */
  verifyAadhaarOtp: (details) =>
    ServiceRequest({
      url: Urls.loginV2.verifyAadharOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  joinFamily: (details) =>
    ServiceRequest({
      serviceName: "joinFamily",
      url: Urls.profile.joinFamily,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  sendFamilyOtp: (details) =>
    ServiceRequest({
      serviceName: "sendFamilyOtp",
      url: Urls.profile.sendFamilyIdOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  verifyFamilyOtp: (details) =>
    ServiceRequest({
      serviceName: "verifyFamilyOtp",
      url: Urls.profile.verifyFamilyOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Sends a one-time password to the selected urban property's registered owner.
   * @param {Object} details Payload containing tenantId, propertyId, and optional ownerMobileNumber.
   * @returns {Promise<Object>} Response containing the OTP reference and masked mobile number.
   */
  sendUrbanPropertyOtp: (details) =>
    ServiceRequest({
      serviceName: "sendUrbanPropertyOtp",
      url: Urls.profile.sendUrbanPropertyOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Verifies an OTP for an urban property and obtains its ownership-consent token.
   * @param {Object} details Payload containing tenantId, propertyId, referenceId, and otp.
   * @returns {Promise<Object>} Verification response containing the consent token and expiry.
   */
  verifyUrbanPropertyOtp: (details) =>
    ServiceRequest({
      serviceName: "verifyUrbanPropertyOtp",
      url: Urls.profile.verifyUrbanPropertyOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  verifyProfile: (details) =>
    ServiceRequest({
      url: Urls.profile.verifyProfile,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

  familySearch: (tenantId, params) =>
    Request({
      url: Urls.profile.familySearch,
      method: "POST",
      auth: true,
      userService: true,
      params: { tenantId, ...params },
    }),

  familyDashboard: (tenantId, familyId) =>
    ServiceRequest({
      url: Urls.profile.familyDashboard,
      data: {},
      params: { tenantId, familyId },
      auth: true,
      method: "POST",
      userService: true,
    }),
  checkAadhaarHof: (data) =>
    ServiceRequest({
      serviceName: "checkAadhaarHof",
      url: Urls.profile.checkAadhaarHof,
      data: { ...data },
      auth: true,
      method: "POST",
      userService: true,
    }),

  isHof: (data, params) =>
    ServiceRequest({
      url: Urls.profile.isHof,
      data: {
        RequestInfo: {
          action: "_isHof",
        },
        ...data,
      },
      params: params,
      auth: true,
      method: "POST",
      userService: true,
    }),

  createFamily: (data, tenantId) =>
    ServiceRequest({
      url: Urls.profile.createFamily,
      data: data,
      params: { tenantId },
      auth: true,
      method: "POST",
      userService: true,
    }),

  updateFamily: (data, params = {}) =>
    ServiceRequest({
      url: Urls.profile.updateFamily,
      data: data,
      params: params,
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Creates or updates a Family ID draft through Draft Service.
   * @param {Object} draft Draft envelope containing the identifier (when updating),
   * tenantId, businessService, moduleName, and draftData.
   * @returns {Promise<Object>} Draft Service save response.
   */
  saveDraft: (draft) =>
    Request({
      url: Urls.draft.save,
      data: { Draft: draft },
      auth: true,
      authHeader: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Searches Family ID drafts using Draft Service criteria.
   * @param {Object} criteria Search criteria such as tenantId, businessService,
   * moduleName, status, offset, and limit.
   * @returns {Promise<Object>} Search response containing matching draft items.
   */
  searchDrafts: (criteria) =>
    Request({
      url: Urls.draft.search,
      data: {
        requestInfo: {
          apiId: "Rainmaker",
          authToken: Digit.UserService.getUser()?.access_token || null,
          userInfo: Digit.UserService.getUser()?.info,
        },
        draftSearchCriteria: criteria,
      },
      auth: true,
      authHeader: true,
      method: "POST",
      userService: true,
    }),

  sendAadhaarOtp: (details) =>
    ServiceRequest({
      url: Urls.loginV2.aadharSendOtp,
      data: details,
      auth: true,
      method: "POST",
    }),
  
  generateRuralPropertyId: (tenantId) =>
    ServiceRequest({
      serviceName: "generateRuralPropertyId",
      url: Urls.profile.createRuralProperty,
      data: { tenantId },
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Service method for Family QR code verification search.
   * @param {string} tenantId - ULB / state tenant identifier.
   * @param {Object} params - Query parameters including familyId.
   * @returns {Promise<Object>} API response containing Families array.
   */
  useFamilyQrCodeService: (tenantId, params) => FamilyService.familySearch(tenantId, params),
};
