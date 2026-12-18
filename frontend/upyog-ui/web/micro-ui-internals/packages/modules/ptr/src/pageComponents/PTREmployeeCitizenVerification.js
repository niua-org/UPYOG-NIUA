import React, { useState } from "react";
import { CardLabel, MobileNumber, OTPInput, SubmitBar, TextInput, Toast } from "@nudmcdgnpm/digit-ui-react-components";

const PTREmployeeCitizenVerification = ({ t, mobileNumber, onMobileChange, onVerified, verified }) => {
  const [stage, setStage] = useState("search");
  const [name, setName] = useState("");
  const [dob, setDob] = useState("");
  const [otp, setOtp] = useState("");
  const [matchedUuids, setMatchedUuids] = useState([]);
  const [loading, setLoading] = useState(false);
  const [toast, setToast] = useState(null);
  const stateId = Digit.ULBService.getStateId();
  const now = new Date();
  const cutoff = new Date(now.getFullYear() - 18, now.getMonth(), now.getDate());
  const maxDob = `${cutoff.getFullYear()}-${String(cutoff.getMonth() + 1).padStart(2, "0")}-${String(cutoff.getDate()).padStart(2, "0")}`;
  const validMobile = /^[6-9][0-9]{9}$/.test(mobileNumber);
  const validDob = /^\d{4}-\d{2}-\d{2}$/.test(dob) && dob <= maxDob;
  const validOtp = /^\d{6}$/.test(otp);

  const fail = (error) => setToast({ error: true, label: error?.response?.data?.Errors?.[0]?.message || error?.response?.data?.error?.message || error?.message || t("CS_SOMETHING_WENT_WRONG") });
  const reset = (value) => {
    setStage("search");
    setOtp("");
    setName("");
    setDob("");
    setMatchedUuids([]);
    onMobileChange(value);
  };
  const search = async () => {
    setLoading(true);
    try {
      const response = await Digit.UserService.userSearch(stateId, { mobileNumber, userType: "CITIZEN" }, {});
      if (!Array.isArray(response?.user)) throw new Error(t("CS_SOMETHING_WENT_WRONG"));
      if (response.user.length === 0) {
        setStage("register");
      } else {
        const uuids = response.user.map((user) => user.uuid).filter(Boolean);
        if (!uuids.length) throw new Error(t("CS_SOMETHING_WENT_WRONG"));
        await Digit.UserService.sendOtp({ otp: { mobileNumber, tenantId: stateId, userType: "citizen", type: "login" } }, stateId);
        setMatchedUuids(uuids);
        setStage("loginOtp");
      }
    } catch (error) {
      fail(error);
    } finally {
      setLoading(false);
    }
  };
  const sendRegisterOtp = async () => {
    setLoading(true);
    try {
      await Digit.UserService.sendOtp({ otp: { mobileNumber, name, dob, tenantId: stateId, userType: "citizen", type: "register" } }, stateId);
      setStage("registerOtp");
    } catch (error) {
      fail(error);
    } finally {
      setLoading(false);
    }
  };
  const verify = async () => {
    setLoading(true);
    try {
      const response = stage === "loginOtp"
        ? await Digit.UserService.authenticate({ username: mobileNumber, password: otp, tenantId: stateId, userType: "citizen" })
        : await Digit.UserService.registerUser({ name, dob, username: mobileNumber, otpReference: otp, tenantId: stateId }, stateId);
      const citizen = response?.UserRequest || response?.user?.[0];
      if (!citizen?.uuid || (stage === "loginOtp" && !matchedUuids.includes(citizen.uuid))) {
        throw new Error(t("CS_SOMETHING_WENT_WRONG"));
      }
      onVerified({ uuid: citizen.uuid, name: citizen.name || name, mobileNumber, emailId: citizen.emailId || "" });
      setOtp("");
      setStage("search");
    } catch (error) {
      fail(error);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div>
      <CardLabel>{t("PTR_MOBILE_NUMBER")} <span className="astericColor">*</span></CardLabel>
      <MobileNumber name="mobileNumber" value={mobileNumber} disable={loading || verified} onChange={reset} />
      {verified ? (
        <>
          <CardLabel>{t("CS_OTP_VERIFIED", { defaultValue: "OTP verified" })}</CardLabel>
          <SubmitBar label={t("CS_COMMON_CHANGE")} disabled={loading} onSubmit={() => reset("")} />
        </>
      ) : stage === "search" ? (
        <SubmitBar label={t("CS_COMMON_SEND_OTP")} disabled={!validMobile || loading} onSubmit={search} />
      ) : null}
      {(stage === "register" || stage === "registerOtp") && !verified && (
        <>
          <CardLabel>{t("CS_CREATE_CITIZEN", { defaultValue: "Register citizen" })}</CardLabel>
          <CardLabel>{t("CORE_COMMON_NAME")} <span className="astericColor">*</span></CardLabel>
          <TextInput name="citizenName" value={name} disable={stage === "registerOtp" || loading} onChange={(event) => setName(event.target.value)} />
          <CardLabel>{t("CORE_COMMON_DOB")} <span className="astericColor">*</span></CardLabel>
          <TextInput type="date" name="citizenDob" value={dob} max={maxDob} disable={stage === "registerOtp" || loading} onChange={(event) => setDob(event.target.value)} />
          {dob && !validDob && <CardLabel>{t("ERR_MINIMUM_AGE_18", { defaultValue: "Minimum age is 18 years" })}</CardLabel>}
          {stage === "register" && <SubmitBar label={t("CS_COMMON_SEND_OTP")} disabled={!name.trim() || !validDob || loading} onSubmit={sendRegisterOtp} />}
        </>
      )}
      {(stage === "loginOtp" || stage === "registerOtp") && !verified && (
        <>
          <CardLabel>{t("CORE_OTP_LABEL")} <span className="astericColor">*</span></CardLabel>
          <OTPInput length={6} value={otp} onChange={setOtp} />
          <SubmitBar label={stage === "loginOtp" ? t("CS_COMMON_VERIFY", { defaultValue: "Verify" }) : t("CS_COMMON_CREATE", { defaultValue: "Create" })} disabled={!validOtp || loading} onSubmit={verify} />
        </>
      )}
      {stage !== "search" && !verified && <SubmitBar label={t("CS_COMMON_CHANGE")} disabled={loading} onSubmit={() => reset(mobileNumber)} />}
      {toast && <Toast error={toast.error} label={toast.label} isDleteBtn onClose={() => setToast(null)} />}
    </div>
  );
};

export default PTREmployeeCitizenVerification;
