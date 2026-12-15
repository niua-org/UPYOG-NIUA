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

  sendUrbanPropertyOtp: (details) =>
    ServiceRequest({
      serviceName: "sendUrbanPropertyOtp",
      url: Urls.profile.sendUrbanPropertyOtp,
      data: details,
      auth: true,
      method: "POST",
      userService: true,
    }),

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
