import { Request } from "../atoms/Utils/Request";

export const CustomService = {

  getResponse: ({url,params,data,plainAccessRequest,useCache = true}) =>
    Request({
      url: url,
      data: data,
      useCache,
      userService: true,
      method: "POST",
      auth: true,
      params: params,
      plainAccessRequest:plainAccessRequest
    }),
};
