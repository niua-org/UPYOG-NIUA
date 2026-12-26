import { CardText, Dropdown, Header, SubmitBar, CardLabel } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useRef, useState } from "react";

/**
 * Verifies or registers a citizen by OTP before an employee starts the application.
 * @param {Object} props Verification props.
 * @param {Object} [props.citizen] Previously verified citizen.
 * @param {Function} props.onChange Receives the verified citizen or clears the selection.
 * @param {Function} props.onContinue Advances to vendor details.
 * @param {function(string): string} props.t Translates prompts and actions.
 * @returns {React.ReactElement} The verification screen.
 */
export default function CitizenVerification({ citizen, onChange, onContinue, t }) {
  const [mobile, setMobile] = useState(citizen?.mobileNumber || "");
  const [accounts, setAccounts] = useState([]);
  const [selected, setSelected] = useState("");
  const [otp, setOtp] = useState("");
  const [name, setName] = useState("");
  const [dob, setDob] = useState("");
  const [stage, setStage] = useState("mobile");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const dialog = useRef(null);
  const tenantId = Digit.ULBService.getStateId();

  const sendOtp = (type) => Digit.UserService.sendOtp({
    otp: { mobileNumber: mobile, tenantId, userType: "citizen", type },
  }, tenantId);

  const run = async (event, action, failure) => {
    event.preventDefault();
    if (busy || citizen) return;
    setBusy(true);
    setError("");
    try {
      await action();
    } catch {
      setError(failure);
    } finally {
      setBusy(false);
    }
  };

  const lookup = async () => {
    if (!/^[6-9][0-9]{9}$/.test(mobile)) return;
    const response = await Digit.UserService.userSearch(tenantId, { mobileNumber: mobile, userType: "CITIZEN" }, {});
    if (!Array.isArray(response?.user)) throw new Error("Invalid citizen search response");
    const matches = response.user.filter((account) => account.uuid && account.active !== false);
    if (response.user.length && !matches.length) throw new Error("No active citizen account");
    if (!response.user.length) {
      setStage("register");
      dialog.current.showModal();
      return;
    }
    await sendOtp("login");
    setAccounts(matches);
    setSelected(matches.length === 1 ? matches[0].uuid : "");
    setStage("verify");
  };

  const finish = (account, expectedUuid, dateOfBirth) => {
    if (!account?.uuid || account.type?.toUpperCase() !== "CITIZEN" ||
        account.mobileNumber !== mobile || (expectedUuid && account.uuid !== expectedUuid)) {
      throw new Error("Unexpected verified account");
    }
    onChange({ uuid: account.uuid, name: account.name, mobileNumber: mobile, emailId: account.emailId, dob: dateOfBirth });
    setOtp("");
    dialog.current.close();
  };

  const verify = async () => {
    if (!selected || !/^[0-9]{6}$/.test(otp)) return;
    const response = await Digit.CustomService.getResponse({
      url: "/user/users/v2/_login", useCache: false,
      data: { authType: "MOBILE_NUMBER", tenantId, mobileNumber: mobile, otp, selectedUserUuid: selected, scope: "read" },
    });
    finish(response?.UserRequest, selected);
  };

  const register = async () => {
    if (stage === "register") {
      if (!name.trim() || !dob) return;
      await sendOtp("register");
      setStage("registerOtp");
      return;
    }
    if (!/^[0-9]{6}$/.test(otp)) return;
    const response = await Digit.UserService.registerUser({
      name: name.trim(), username: mobile, mobileNumber: mobile, dob: dob.split("-").reverse().join("/"), otpReference: otp, tenantId,
    }, tenantId);
    finish(response?.UserRequest || response?.user?.[0], undefined, dob);
  };

  const reset = () => {
    setStage("mobile");
    setAccounts([]);
    setSelected("");
    setOtp("");
    setName("");
    setDob("");
    setError("");
  };

  const renderOtpField = (showRequired = false) => (
    <label className="sv-verification-otp"><span>{t("SV_VERIFICATION_OTP_LABEL")}{showRequired && <span className="sv-registration-required" aria-hidden="true"> *</span>}</span><input inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" placeholder={t("SV_VERIFICATION_OTP_PLACEHOLDER")} maxLength={6}
      required value={otp} onChange={(event) => setOtp(event.target.value.replace(/\D/g, ""))} /></label>
  );
  const accountOptions = (citizen ? [citizen] : accounts).map(({ uuid, name, emailId }) => ({ uuid, label: `${name} · ${emailId || uuid.slice(-8)}` }));
  const registering = stage === "register" || stage === "registerOtp";

  return (
    <section className="sv-application-documents sv-citizen-verification" aria-labelledby="sv-verification-title">
      <header className="sv-application-documents-heading">
        <Header id="sv-verification-title">{t("SV_VERIFY_CITIZEN")}</Header>
      </header>
      <div className="sv-application-documents-panel">
        {citizen && (
          <div className="sv-verification-confirmation">
            <div className="sv-review-notice" role="status">
              <CardText className="strong">{t("SV_CITIZEN_VERIFIED")}</CardText>
              <CardText className="p">{t("SV_VERIFICATION_SUCCESS_GUIDANCE", { name: citizen.name })}</CardText>
            </div>
          </div>
        )}
        {!citizen && (
          <>
            <CardText className="sv-verification-hint" role="status">
              {stage === "verify" ? t("SV_VERIFICATION_OTP_HINT") : t("SV_VERIFICATION_MOBILE_HINT")}
            </CardText>
          </>
        )}
        {!citizen && stage === "mobile" && (
          <>
            <CardText className="sv-verification-hint">
              {t("SV_VERIFICATION_REGISTRATION_HINT")}
            </CardText>
          </>
        )}
        {error && !registering && (
          <div className="sv-verification-banner sv-verification-banner-error" role="alert">
            <div>
              <CardText className="strong">{t("SV_VERIFICATION_ERROR_TITLE")}</CardText>
              <CardText className="p">{t(error)}</CardText>
            </div>
          </div>
        )}
        <form className={!citizen && stage === "mobile" ? "sv-verification-send" : undefined}
          onSubmit={(event) => run(event, stage === "verify" ? verify : lookup,
          stage === "verify" ? "SV_VERIFICATION_OTP_FAILURE" : "SV_VERIFICATION_LOOKUP_FAILURE")}>
          <label className="sv-verification-number">{t("SV_VERIFICATION_MOBILE_LABEL")}
            <span className="sv-verification-phone"><span aria-hidden="true">+91</span>
            <input type="tel" inputMode="numeric" pattern="[6-9][0-9]{9}" placeholder={t("SV_VERIFICATION_MOBILE_PLACEHOLDER")} maxLength={10} required
              value={citizen?.mobileNumber || mobile} disabled={!!citizen} readOnly={stage !== "mobile" || busy}
              onChange={(event) => setMobile(event.target.value.replace(/\D/g, ""))} />
            </span>
          </label>
          {(citizen || stage === "verify") && <>
            {(citizen || accounts.length > 1) && (
              <div className="sv-verification-account" role="group" aria-labelledby="sv-verification-account-label">
                <span id="sv-verification-account-label">{t("SV_VERIFICATION_ACCOUNT_LABEL")}</span>
                <Dropdown option={accountOptions} optionKey="label"
                  selected={accountOptions.find(({ uuid }) => uuid === (citizen?.uuid || selected))}
                  select={(option) => setSelected(option?.uuid || "")}
                  placeholder={t("SV_VERIFICATION_ACCOUNT_PLACEHOLDER")} disable={busy || !!citizen} />
              </div>
            )}
            {citizen ? (
              <label className="sv-verification-otp">{t("SV_VERIFICATION_OTP_LABEL")}
                <input type="text" value="••••••" disabled />
              </label>
            ) : renderOtpField()}
          </>}
          <div className="sv-verification-actions">
            {!citizen && stage === "verify" && (
              <>
                <SubmitBar className="secondary-button" disabled={busy} onSubmit={reset} label={t("SV_VERIFICATION_CHANGE_NUMBER")} />
              </>
            )}
            {!citizen && !registering && (
              <>
                <SubmitBar 
                  submit 
                  disabled={busy || (stage === "verify" ? !selected || otp.length !== 6 : !/^[6-9][0-9]{9}$/.test(mobile))} 
                  label={stage === "verify" ? t("SV_VERIFICATION_VERIFY_OTP") : t("SV_VERIFICATION_SEND_OTP")} 
                />
              </>
            )}
            {citizen && (
              <>
                <SubmitBar className="sv-verification-continue" onSubmit={onContinue} label={t("COMMON_NEXT")} />
              </>
            )}
          </div>
        </form>
      </div>
      <dialog ref={dialog} aria-labelledby="sv-registration-title" onCancel={(event) => event.preventDefault()}>
        <form onSubmit={(event) => run(event, register, "SV_VERIFICATION_REGISTRATION_FAILURE")}>
          <header className="sv-registration-heading">
            <CardLabel id="sv-registration-title">{t("SV_VERIFICATION_REGISTER")}</CardLabel>
            <CardText className="sv-verification-mobile">+91-{mobile}</CardText>
          </header>
          <div className="sv-registration-fields">
            <label><span>{t("SV_VERIFICATION_NAME")}<span className="sv-registration-required" aria-hidden="true"> *</span></span><input value={name} required readOnly={stage === "registerOtp"} onChange={(event) => setName(event.target.value)} /></label>
            <label><span>{t("SV_VERIFICATION_DOB")}<span className="sv-registration-required" aria-hidden="true"> *</span></span><input type="date" value={dob} max={new Date().toLocaleDateString("en-CA")} required readOnly={stage === "registerOtp"} onChange={(event) => setDob(event.target.value)} /></label>
            {stage === "registerOtp" && renderOtpField(true)}
            {error && <div className="sv-verification-banner sv-verification-banner-error" role="alert">
              <span aria-hidden="true">!</span><p>{t(error)}</p>
            </div>}
          </div>
          <footer className="sv-verification-actions">
            <SubmitBar 
              className="secondary-button" 
              disabled={busy} 
              onSubmit={() => { dialog.current.close(); reset(); }} 
              label={t("SV_VERIFICATION_CANCEL")} 
            />
            <SubmitBar 
              submit 
              disabled={busy || (stage === "verify" ? !selected || otp.length !== 6 : !/^[6-9][0-9]{9}$/.test(mobile))} 
              label={stage === "verify" ? t("SV_VERIFICATION_VERIFY_AND_REGISTER") : t("SV_VERIFICATION_SEND_REGISTRATION_OTP")} 
            />
          </footer>
        </form>
      </dialog>
    </section>
  );
}
