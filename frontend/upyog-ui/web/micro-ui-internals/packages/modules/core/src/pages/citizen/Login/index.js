import React, { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { AppContainer, BackButton, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { Route, Routes, useLocation } from "react-router-dom";
import { loginSteps } from "./config";
import SelectMobileNumber from "./SelectMobileNumber";
import SelectOtp from "./SelectOtp";
import SelectName from "./SelectName";
import { subYears, format } from "date-fns";
import LoginLayout from "../../../components/LoginLayout";
import SelectLoginPage from "./SelectLoginPage";
const TYPE_REGISTER = { type: "register" };
const TYPE_LOGIN = { type: "login" };
const DEFAULT_USER = "digit-user";
const DEFAULT_REDIRECT_URL = "/upyog-ui/citizen";

/* set citizen details to enable backward compatiable */
const setCitizenDetail = (userObject, token, tenantId) => {
  let locale = JSON.parse(sessionStorage.getItem("Digit.initData"))?.value?.selectedLanguage;
  localStorage.setItem("Citizen.tenant-id", tenantId);
  localStorage.setItem("tenant-id", tenantId);
  localStorage.setItem("citizen.userRequestObject", JSON.stringify(userObject));
  localStorage.setItem("locale", locale);
  localStorage.setItem("Citizen.locale", locale);
  localStorage.setItem("token", token);
  localStorage.setItem("Citizen.token", token);
  localStorage.setItem("user-info", JSON.stringify(userObject));
  localStorage.setItem("Citizen.user-info", JSON.stringify(userObject));
};

const getFromLocation = (state, searchParams) => {
  return state?.from || searchParams?.from || DEFAULT_REDIRECT_URL;
};

const Login = ({ stateCode, isUserRegistered = true, layout }) => {
  const { t } = useTranslation();
  const location = useLocation();
  const { path } = Digit.Hooks.useModuleBasePath();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [user, setUser] = useState(null);
  const [error, setError] = useState(null);
  const [isOtpValid, setIsOtpValid] = useState(true);
  const [tokens, setTokens] = useState(null);
  const [params, setParmas] = useState(isUserRegistered ? {} : location?.state?.data);
  const [errorTO, setErrorTO] = useState(null);
  const searchParams = Digit.Hooks.useQueryParams();
  const [canSubmitName, setCanSubmitName] = useState(false);
  const [canSubmitOtp, setCanSubmitOtp] = useState(true);
  const [canSubmitNo, setCanSubmitNo] = useState(true);

  useEffect(() => {
    let errorTimeout;
    if (error) {
      if (errorTO) {
        clearTimeout(errorTO);
        setErrorTO(null);
      }
      errorTimeout = setTimeout(() => {
        setError("");
      }, 5000);
      setErrorTO(errorTimeout);
    }
    return () => {
      errorTimeout && clearTimeout(errorTimeout);
    };
  }, [error]);

  useEffect(() => {
    if (!user) {
      return;
    }
    Digit.SessionStorage.set("citizen.userRequestObject", user);
    Digit.UserService.setUser(user);
    setCitizenDetail(user?.info, user?.access_token, stateCode);
    const redirectPath = location.state?.from || DEFAULT_REDIRECT_URL;
    if (!Digit.ULBService.getCitizenCurrentTenant(true)) {
      navigate("/upyog-ui/citizen/", {
        replace: true,
        state: {
          redirectBackTo: redirectPath,
        },
      });
    } else {
      navigate(redirectPath, { replace: true });
    }
  }, [user]);

  const stepItems = useMemo(() =>
    loginSteps.map(
      (step) => {
        const texts = {};
        for (const key in step.texts) {
          texts[key] = t(step.texts[key]);
        }
        return { ...step, texts };
      },
      [t]
    )
  );

  const getUserType = () => "citizen";

  const handleOtpChange = (otp) => {
    setParmas({ ...params, otp });
  };

  const handleMobileChange = (event) => {
    const { value } = event.target;
    setParmas({ ...params, mobileNumber: value });
  };

  // for aadhar card
  const handleAadharChange = (event) => {
    const { value } = event.target;
    setParmas({ ...params, aadharNumber: value });
  };

  // for family id
  const handleFamilyIdChange = (event) => {
    const { value } = event.target;
    setParmas({ ...params, familyId: value });
  };

  const selectMobileNumber = async (formData) => {
    setCanSubmitNo(false);
    const mobileNumber = params.mobileNumber || formData?.mobileNumber;
    setParmas({ ...params, mobileNumber });
    const data = {
      mobileNumber,
      tenantId: stateCode,
      userType: "citizen",
    };
    if (isUserRegistered) {
      const [res, err] = await sendOtp({ otp: { ...data, ...TYPE_LOGIN } });
      if (!err) {
        setCanSubmitNo(true);
        navigate(`${path}/otp`, { state: { from: getFromLocation(location.state, searchParams), role: location.state?.role } });
        return;
      } else {
        setCanSubmitNo(true);
        if (!(location.state && location.state.role === "FSM_DSO")) {
          navigate(`/upyog-ui/citizen/register/name`, { state: { from: getFromLocation(location.state, searchParams), data: data } });
        }
      }
      if (location.state?.role) {
        setCanSubmitNo(true);
        setError(location.state?.role === "FSM_DSO" ? t("ES_ERROR_DSO_LOGIN") : "User not registered.");
      }
      if (location.state?.role) {
        setCanSubmitNo(true);
        setError(location.state?.role === "WT_VENDOR" ? t("ES_ERROR_WT_VENDOR_LOGIN") : "User not registered.");
      }
    } else {
      const [res, err] = await sendOtp({ otp: { ...data, ...TYPE_REGISTER } });
      if (!err) {
        setCanSubmitNo(true);
        navigate(`${path}/otp`, { state: { from: getFromLocation(location.state, searchParams) } });
        return;
      }
      setCanSubmitNo(true);
    }
  };

  // Aadhar Login Integration, send aadhar number in the request 
  const selectAadharNumber = async (formData) => {
    const aadharNumber = params.aadharNumber || formData?.aadharNumber;
    const requestData = {
      aadhaarNumber: aadharNumber
    }
    const [res, err] = await sendAadhaarOtp(requestData);
    if (!err) {
      setParmas({ ...params, aadharNumber, txnId: res?.txnId });
      navigate(`${path}/otp`, { state: { from: getFromLocation(location.state, searchParams), role: location.state?.role, authType: "AADHAAR" } });
    } else {
      setError(err?.response?.data?.message || t("AADHAAR_OTP_SEND_FAILED"));
    }
  };

  // function to hit family id apis
  const selectFamilyId = async (formData) => {
    const familyId = params.familyId || formData?.familyId;
    // TODO: Family ID flow logic (different payload / API)
    console.log("Family ID submit", familyId);
  };
  function selectCommencementDate(value) {
    const appDate = new Date();
    const proposedDate = format(subYears(appDate, 18), "yyyy-MM-dd").toString();

    if (convertDateToEpoch(proposedDate) <= convertDateToEpoch(value)) {
      return true;
    } else {
      return false;
    }
  }
  const selectName = async (name) => {
    const data = {
      ...params,
      tenantId: stateCode,
      userType: getUserType(),
      ...name,
    };
    if (selectCommencementDate(name.dob)) {
      setError("Minimum age should be 18 years");
      setTimeout(() => {
        setError(false);
      }, 3000);
    } else {
      setParmas({ ...params, ...name });
      setCanSubmitName(true);
      const [res, err] = await sendOtp({ otp: { ...data, ...TYPE_REGISTER } });
      if (res) {
        setCanSubmitName(false);
        navigate(`${path}/otp`, { state: { from: getFromLocation(location.state, searchParams) } });
      } else {
        setCanSubmitName(false);
      }
    }
  };

  const selectOtp = async () => {
    try {
      setIsOtpValid(true);
      setCanSubmitOtp(false);
      const { mobileNumber, otp, name, dob, aadharNumber, txnId } = params;
      const authType = location.state?.authType;
      if (authType === "AADHAAR") {
        // Aadhaar login flow
        const requestData = {
          authType: "AADHAAR",
          tenantId: stateCode,
          aadhaarNumber: aadharNumber,
          otp: otp,
          txnId: txnId,
          scope: "read write",
        };
        const { ResponseInfo, UserRequest: info, ...tokens } = await Digit.UserService.newAuthenticate(requestData);
        if (window?.globalConfigs?.getConfig("ENABLE_SINGLEINSTANCE")) {
          info.tenantId = Digit.ULBService.getStateId();
        }
        setUser({ info, ...tokens });
      }
      else if (isUserRegistered) {
        const requestData = {
          username: mobileNumber ? mobileNumber : sessionStorage.getItem("userName"),
          password: otp,
          tenantId: stateCode,
          userType: getUserType(),
        };
        const newRequestData = {
          authType: "MOBILE",
          tenantId: stateCode,
          mobileNumber: mobileNumber ? mobileNumber : sessionStorage.getItem("userName"),
          otp: otp,
          scope: "read write" // TODO: Check if scope is needed for mobile login, as it is not present in the original requestData
        }
        // const { ResponseInfo, UserRequest: info, ...tokens } = await Digit.UserService.authenticate(requestData);
        const { ResponseInfo, UserRequest: info, ...tokens } = await Digit.UserService.newAuthenticate(newRequestData);

        if (location.state?.role) {
          const roleInfo = info.roles.find((userRole) => userRole.code === location.state.role);
          if (!roleInfo || !roleInfo.code) {
            setError(t("ES_ERROR_USER_NOT_PERMITTED"));
            setTimeout(() => navigate(DEFAULT_REDIRECT_URL, { replace: true }), 5000);
            return;
          }
        }
        if (window?.globalConfigs?.getConfig("ENABLE_SINGLEINSTANCE")) {
          info.tenantId = Digit.ULBService.getStateId();
        }

        setUser({ info, ...tokens });
      } else if (!isUserRegistered) {
        // HTML date input is yyyy-MM-dd; egov-user expects dd/MM/yyyy
        const formattedDob =
          dob && String(dob).includes("-") ? String(dob).split("-").reverse().join("/") : dob;
        const requestData = {
          name,
          username: mobileNumber,
          otpReference: otp,
          tenantId: stateCode,
          ...(formattedDob ? { dob: formattedDob } : {}),
        };

        const { ResponseInfo, UserRequest: info, ...tokens } = await Digit.UserService.registerUser(requestData, stateCode);

        if (window?.globalConfigs?.getConfig("ENABLE_SINGLEINSTANCE")) {
          info.tenantId = Digit.ULBService.getStateId();
        }

        setUser({ info, ...tokens });
      }
    } catch (err) {
      setCanSubmitOtp(true);
      setIsOtpValid(false);
    }
  };

  const resendOtp = async () => {
    const { mobileNumber } = params;
    const data = {
      mobileNumber,
      tenantId: stateCode,
      userType: getUserType(),
    };
    if (!isUserRegistered) {
      const [res, err] = await sendOtp({ otp: { ...data, ...TYPE_REGISTER } });
    } else if (isUserRegistered) {
      const [res, err] = await sendOtp({ otp: { ...data, ...TYPE_LOGIN } });
    }
  };

  const sendOtp = async (data) => {
    try {
      const res = await Digit.UserService.sendOtp(data, stateCode);
      return [res, null];
    } catch (err) {
      return [null, err];
    }
  };

  const sendAadhaarOtp = async (data) => {
    try {
      const res = await Digit.FamilyService.sendAadhaarOtp(data);
      return [res, null];
    } catch (err) {
      return [null, err];
    }
  };

  const footer = error && <Toast error={true} label={error} onClose={() => setError(null)} />;

  return (
    <LoginLayout footer={footer} layout={layout}>
      <Routes>
        <Route
          index
          element={
            // <SelectMobileNumber
            //   onSelect={selectMobileNumber}
            //   config={stepItems[0]}
            //   mobileNumber={params.mobileNumber || ""}
            //   onMobileChange={handleMobileChange}
            //   canSubmit={canSubmitNo}
            //   showRegisterLink={isUserRegistered && !location.state?.role}
            //   t={t}
            //   onAadharSelect={selectAadharNumber}
            //   aadharNumber={params.aadharNumber || ""}
            //   onAadharChange={handleAadharChange}
            // />
            <SelectLoginPage
              onSelect={selectMobileNumber}
              config={stepItems[0]}
              mobileNumber={params.mobileNumber || ""}
              onMobileChange={handleMobileChange}
              canSubmit={canSubmitNo}
              showRegisterLink={isUserRegistered && !location.state?.role}
              t={t}
              onAadharSelect={selectAadharNumber}
              aadharNumber={params.aadharNumber || ""}
              onAadharChange={handleAadharChange}
              familyId={params.familyId || ""}
              onFamilyIdChange={handleFamilyIdChange}
              onFamilyIdSelect={selectFamilyId}
            />
          }
        />
        <Route
          path="otp"
          element={
            <SelectOtp
              config={{
                ...stepItems[1],
                texts: {
                  ...stepItems[1].texts,
                  cardText: `${stepItems[1].texts.cardText} ${params.mobileNumber?.replace(/.(?=.{4})/g, "X") || ""}`,
                },
              }}
              onOtpChange={handleOtpChange}
              onResend={resendOtp}
              onSelect={selectOtp}
              otp={params.otp}
              error={isOtpValid}
              canSubmit={canSubmitOtp}
              t={t}
            />
          }
        />
        <Route path="name" element={<SelectName config={stepItems[2]} onSelect={selectName} t={t} isDisabled={canSubmitName} />} />
      </Routes>
    </LoginLayout>
  );
};

export default Login;
export const convertDateToEpoch = (dateString, dayStartOrEnd = "dayend") => {
  //example input format : "2018-10-02"
  try {
    const parts = dateString.match(/(\d{4})-(\d{1,2})-(\d{1,2})/);
    const DateObj = new Date(Date.UTC(parts[1], parts[2] - 1, parts[3]));
    DateObj.setMinutes(DateObj.getMinutes() + DateObj.getTimezoneOffset());
    if (dayStartOrEnd === "dayend") {
      DateObj.setHours(DateObj.getHours() + 24);
      DateObj.setSeconds(DateObj.getSeconds() - 1);
    }
    return DateObj.getTime();
  } catch (e) {
    return dateString;
  }
};
