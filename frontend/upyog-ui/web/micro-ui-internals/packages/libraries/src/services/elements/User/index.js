import Urls from "../../atoms/urls";
import { Request, ServiceRequest } from "../../atoms/Utils/Request";
import { Storage } from "../../atoms/Utils/Storage";

export const UserService = {
  authenticate: (details) => {
    const data = new URLSearchParams();
    Object.entries(details).forEach(([key, value]) => data.append(key, value));
    data.append("scope", "read");
    data.append("grant_type", "password");
    return ServiceRequest({
      serviceName: "authenticate",
      url: Urls.Authenticate,
      data,
      headers: {
        authorization: `Basic ${window?.globalConfigs?.getConfig("JWT_TOKEN") || "ZWdvdi11c2VyLWNsaWVudDo="}`,
        "Content-Type": "application/x-www-form-urlencoded",
      },
    });
  },
  logoutUser: () => {
    const currentUrl = (window.location.pathname || window.location.href || "").toLowerCase();
    const isCitizenUrl = currentUrl.includes("citizen");
    const isEmployeeUrl = currentUrl.includes("employee");
    let user = UserService.getUser();
    if (!user || !user.info || !user.access_token) return false;
    const { type } = user.info;
    const isCitizen = isCitizenUrl ? true : isEmployeeUrl ? false : type === "CITIZEN";
    return ServiceRequest({
      serviceName: "logoutUser",
      url: Urls.UserLogout,
      data: { access_token: user?.access_token },
      auth: true,
      params: { tenantId: isCitizen ? Digit.ULBService.getStateId() : Digit.ULBService.getCurrentTenantId() },
    });
  },
  getType: () => {
    return Storage.get("userType") || "citizen";
  },
  setType: (userType) => {
    Storage.set("userType", userType);
    Storage.set("user_type", userType);
  },
  getUser: () => {
    return Digit.SessionStorage.get("User");
  },
  logout: async () => {
    const currentUrl = (window.location.pathname || window.location.href || "").toLowerCase();
    const isCitizenUrl = currentUrl.includes("citizen");
    const isEmployeeUrl = currentUrl.includes("employee");
    const userType = UserService.getType();
    try {
      await UserService.logoutUser();
    } catch (e) {
    } finally {
      window.localStorage.clear();
      window.sessionStorage.clear();
      if (isCitizenUrl) {
        window.location.replace("/upyog-ui/citizen");
      } else if (isEmployeeUrl) {
        window.location.replace("/upyog-ui/employee/user/login");
      } else if (userType === "citizen") {
        window.location.replace("/upyog-ui/citizen");
      } else {
        window.location.replace("/upyog-ui/employee/user/login");
      }
    }
  },
  sendOtp: (details, stateCode) =>
    ServiceRequest({
      serviceName: "sendOtp",
      url: Urls.OTP_Send,
      data: details,
      auth: false,
      params: { tenantId: stateCode },
    }),
  setUser: (data) => {
    return Digit.SessionStorage.set("User", data);
  },
  setExtraRoleDetails: (data) => {
    const userDetails = Digit.SessionStorage.get("User");
    return Digit.SessionStorage.set("User", { ...userDetails, extraRoleInfo: data });
  },
  getExtraRoleDetails: () => {
    return Digit.SessionStorage.get("User")?.extraRoleInfo;
  },
  registerUser: (details, stateCode) =>
    ServiceRequest({
      serviceName: "registerUser",
      url: Urls.RegisterUser,
      data: {
        User: details,
      },
      params: { tenantId: stateCode },
    }),
  updateUser: async (details, stateCode) =>
    ServiceRequest({
      serviceName: "updateUser",
      url: Urls.UserProfileUpdate,
      auth: true,
      data: {
        user: details,
      },
      params: { tenantId: stateCode },
    }),

  hasAccess: (accessTo) => {
    const user = Digit.UserService.getUser();
    if (!user || !user.info) return false;
    const { roles } = user.info;
    return roles && Array.isArray(roles) && roles.filter((role) => accessTo.includes(role.code)).length;
  },

  changePassword: (details, stateCode) =>
    ServiceRequest({
      serviceName: "changePassword",
      url: Digit.SessionStorage.get("User")?.info ? Urls.ChangePassword1 : Urls.ChangePassword,
      data: {
        ...details,
      },
      auth: true,
      params: { tenantId: stateCode },
    }),

  employeeSearch: (tenantId, filters) => {
    return Request({
      url: Urls.EmployeeSearch,
      params: { tenantId, ...filters },
      auth: true,
    });
  },
  userSearch: async (tenantId, data, filters) => {
    return Request({
      url: Urls.UserSearch,
      params: { ...filters },
      method: "POST",
      auth: true,
      userService: true,
      data: data.pageSize ? { tenantId, ...data } : { tenantId, ...data, pageSize: "100" },
    });
  },
  userProfileSearch: async (tenantId, data, filters) => {
    return Request({
      url: Urls.profile.userSearch,
      params: { ...filters },
      method: "POST",
      auth: true,
      userService: true,
      data: data.pageSize ? { tenantId, ...data } : { tenantId, ...data, pageSize: "100" },
    });
  },
  userCreate: async (tenantId, user, filters) => {
    return Request({
      url: Urls.UserCreate,
      params: { ...filters },
      method: "POST",
      auth: false,
      userService: false,
      data: { user: { tenantId, ...user } },
    });
  },
  // user search for user profile
  userSearchNewV2: async (tenantId, data, filters) => {
    return Request({
      url: Urls.UserSearchNewV2,
      params: { ...filters },
      method: "POST",
      auth: true,
      userService: true,
      data: data.pageSize ? { tenantId, ...data } : { tenantId, ...data, pageSize: "100" },
    });
  },

  //create address for user
  createAddressV2: async (details, stateCode, userUuid) =>
    ServiceRequest({
      serviceName: "createAddress",
      url: Urls.profile.createAddress,
      auth: true,
      userService: true,
      data: {
        address: details,
        uuid: userUuid,
      },
      params: { tenantId: stateCode },
    }),

  //update address for user
  updateAddressV2: async (details, stateCode) =>
    ServiceRequest({
      serviceName: "updateAddress",
      url: Urls.profile.updateAddress,
      auth: true,
      userService: true,
      data: {
        address: details
      },
      params: { tenantId: stateCode },
    }),

  searchAddress: async (userUuid, tenantId) =>
    ServiceRequest({
      serviceName: "searchAddress",
      url: Urls.profile.searchAddress,
      auth: true,
      userService: true,
      data: {
        uuid: userUuid,
        tenantId: tenantId,
      }
    }),

  /**
   * Sends an OTP to the citizen's Aadhaar-linked mobile number.
   * @param {Object} details - Payload containing aadhaarNumber.
   * @returns {Promise<Object>} API response containing txnId, referenceId, and masked mobile number.
   */
  sendAadhaarOtp: (details) =>
    ServiceRequest({
      url: Urls.loginV2.aadharSendOtp,
      data: details,
      auth: true,
      method: "POST",
    }),

  newAuthenticate: (details) =>
    ServiceRequest({
      url: Urls.loginV2.userLogin,
      data: details,
      auth: false,
      method: "POST",
    }),

  /**
   * Creates a new family entity with member relationships and designated Head of Family.
   * @param {Object} data - Expected payload shape { Family: { tenantId, headUserUuid, familyMembers: [...] } }.
   * @param {string} tenantId - Tenant identifier (e.g. state or ULB tenantId).
   * @returns {Promise<{ Families: Array<{ familyId: string }> }>} Promise resolving to response containing created family details.
   */
  createFamily: (data, tenantId) =>
    ServiceRequest({
      url: Urls.profile.createFamily,
      data: data,
      params: { tenantId },
      auth: true,
      method: "POST",
      userService: true,
    }),

  /**
   * Updates family details and advances workflow transitions (e.g. APPROVE, REJECT).
   *
   * @param {Object} data - Update request body containing Family entity and workflow object.
   * @param {Object} [params={}] - Optional URL query parameters.
   * @returns {Promise<Object>} API response promise.
   */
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
   * Checks whether the authenticated user is the designated Head of Family (HOF) for a given familyId.
   * @param {Object} data - Expected payload shape { familyId, tenantId }.
   * @param {Object} [params] - Optional query parameters, e.g. { tenantId }.
   * @returns {Promise<{ isHof: boolean, familyId: string, userUuid: string, headUserUuid: string }>}
   */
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

  createUserDocument: async (documents, tenantId) =>
    ServiceRequest({
      serviceName: "createUserDocument",
      url: Urls.profile.createDocument,
      auth: true,
      userService: true,
      data: {
        documents: documents,
      },
      params: { tenantId: tenantId },
    }),

  // update a single user document
  updateUserDocument: async (document, tenantId, userUuid) =>
    ServiceRequest({
      serviceName: "updateUserDocument",
      url: Urls.profile.updateDocument,
      auth: true,
      userService: true,
      data: {
        tenantId,
        uuid: userUuid,
        document,
      },
      params: { tenantId },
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

  /**
   * Searches for family records matching criteria (e.g. familyId, tenantId).
   * @param {string} tenantId - ULB / state tenant identifier.
   * @param {Object} params - Query parameters including familyId.
   * @returns {Promise<Object>} API response containing Families array.
   */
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

  /**
   * Service method for Family QR code verification search.
   * @param {string} tenantId - ULB / state tenant identifier.
   * @param {Object} params - Query parameters including familyId.
   * @returns {Promise<Object>} API response containing Families array.
   */
  useFamilyQrCodeService: (tenantId, params) =>
    UserService.familySearch(tenantId, params),

};
