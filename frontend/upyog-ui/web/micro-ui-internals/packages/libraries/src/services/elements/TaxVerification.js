import Urls from "../atoms/urls";
import { ServiceRequest } from "../atoms/Utils/Request";

/**
 * All Pan, Tan, Gst Verification functions and endpoints call added here
 */
export const TaxVerificationService = {
  verifyPan: (data) =>
    ServiceRequest({
      url: Urls.taxVerification.verifyPan,
      data,
      auth: true,
      method: "POST",
      userService: true,
    }),
  verifyTan: (data) =>
    ServiceRequest({
      url: Urls.taxVerification.verifyTan,
      data,
      auth: true,
      method: "POST",
      userService: true,
    }),
  searchGst: (data) =>
    ServiceRequest({
      url: Urls.taxVerification.searchGst,
      data,
      auth: true,
      method: "POST",
      userService: true,
    }),
};
