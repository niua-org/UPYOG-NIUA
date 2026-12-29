import React, { useState } from "react";
import MobileNumber from "../atoms/MobileNumber";
import CardLabel from "../atoms/CardLabel";
import SubmitBar from "../atoms/SubmitBar";
import Dropdown from "../atoms/Dropdown";
import OTPInput from "../atoms/OTPInput";
import Modal from "../hoc/Modal";
import Card from "../atoms/Card";
import TextInput from "../atoms/TextInput";
import Toast from "../atoms/Toast";
import CardLabelError from "../atoms/CardLabelError";
import DatePicker from "../atoms/DatePicker";
import { CloseSvg } from "../atoms/svgindex";

/**
 * EmployeeCitizenVerification component allows employees to verify an existing citizen
 * via OTP or register a new citizen account when creating an application on their behalf.
 *
 * @param {Object} props
 * @param {Function} props.t - Translation function.
 * @param {string} [props.mobileNumber=""] - Citizen mobile number input value.
 * @param {Function} props.onMobileChange - Callback invoked when the mobile number changes.
 * @param {Function} props.onCitizenVerified - Callback invoked with verified citizen details (`{ uuid, name, mobileNumber, emailId, userInfo }`).
 * @param {Function} [props.onReset] - Optional callback invoked when resetting the verified citizen.
 * @param {boolean} [props.isVerified=false] - Whether the citizen mobile number has been verified.
 */
const EmployeeCitizenVerification = ({
  t,
  mobileNumber = "",
  onMobileChange,
  onCitizenVerified,
  onReset,
  isVerified = false,
}) => {
  const stateId = Digit.ULBService.getStateId();
  const today = new Date();
  // Minimum age cutoff (18 years) for new citizen registration
  const cutoff18Date = new Date(today.getFullYear() - 18, today.getMonth(), today.getDate());
  const maxDobDate = cutoff18Date.toISOString().split("T")[0];
  const isUnder18 = (dobStr) => (dobStr ? new Date(dobStr) > cutoff18Date : false);
  const [matchedUsers, setMatchedUsers] = useState([]);
  const [selectedUser, setSelectedUser] = useState(null);
  const [otpSent, setOtpSent] = useState(false);
  const [otp, setOtp] = useState("");
  const [isLoading, setIsLoading] = useState(false);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [newName, setNewName] = useState("");
  const [newDob, setNewDob] = useState("");
  const [registerOtpSent, setRegisterOtpSent] = useState(false);
  const [registerOtp, setRegisterOtp] = useState("");
  const [showToast, setShowToast] = useState(null);

  const isValidMobile = /^[6-9][0-9]{9}$/.test(mobileNumber);

  // Send login OTP and look up matching citizen profiles; open registration modal if not found
  const handleSendOtp = async () => {
    if (!isValidMobile) return;
    setIsLoading(true);
    try {
      await Digit.UserService.sendOtp(
        {
          otp: {
            mobileNumber,
            tenantId: stateId,
            userType: "citizen",
            type: "login",
          },
        },
        stateId
      );
      const userRes = await Digit.UserService.userSearch(
        stateId,
        { mobileNumber, userType: "CITIZEN" },
        {}
      );
      const users = userRes?.user || [];
      setMatchedUsers(users);
      setSelectedUser(users.length === 1 ? users[0] : null);
      setOtpSent(true);
      setShowToast({ error: false, label: t("CS_OTP_SENT_SUCCESSFULLY")});
    } catch (err) {
      setOtpSent(false);
      setShowToast({ error: true, label: t("ERR_USER_DOES_NOT_EXIST")});
      setShowCreateModal(true);
    } finally {
      setIsLoading(false);
    }
  };

  // Authenticate selected citizen with OTP and emit verified user details
  const handleVerifyOtp = async () => {
    if (!otp || otp.length < 6) return;
    setIsLoading(true);
    try {
      const targetUser = selectedUser || matchedUsers[0];
      const res = await Digit.UserService.newAuthenticate({
        authType: "MOBILE",
        tenantId: stateId,
        mobileNumber,
        otp,
        scope: "read write",
      });
      const verifiedUser = res?.UserRequest || targetUser || {};
      onCitizenVerified({
        uuid: verifiedUser.uuid || targetUser?.uuid,
        name: verifiedUser.name || targetUser?.name || "",
        mobileNumber: verifiedUser.mobileNumber || mobileNumber,
        emailId: verifiedUser.emailId || targetUser?.emailId || "",
        userInfo: verifiedUser,
      });
      setOtpSent(false);
      setShowToast({ error: false, label: t("CS_OTP_VERIFIED")});
    } catch (err) {
      const msg = err?.response?.data?.Errors?.[0]?.message || err?.response?.data?.error_description || t("CS_INVALID_OTP");
      setShowToast({ error: true, label: msg });
    } finally {
      setIsLoading(false);
    }
  };

  // Send registration OTP before creating a new citizen profile
  const handleSendRegisterOtp = async () => {
    if (!newName || !newDob || isUnder18(newDob)) return;
    setIsLoading(true);
    try {
      await Digit.UserService.sendOtp(
        {
          otp: {
            mobileNumber,
            name: newName,
            dob: newDob,
            tenantId: stateId,
            userType: "citizen",
            type: "register",
          },
        },
        stateId
      );
      setRegisterOtpSent(true);
      setShowToast({ error: false, label: t("CS_OTP_SENT_SUCCESSFULLY")});
    } catch (err) {
      const msg = err?.response?.data?.Errors?.[0]?.message || t("CS_SOMETHING_WENT_WRONG");
      setShowToast({ error: true, label: msg });
    } finally {
      setIsLoading(false);
    }
  };

  // Register a new citizen account using the verified OTP and emit created user details
  const handleCreateCitizen = async () => {
    if (!newName || !newDob || !registerOtp || registerOtp.length < 6) return;
    setIsLoading(true);
    try {
      const res = await Digit.UserService.registerUser(
        {
          name: newName,
          dob: newDob,
          username: mobileNumber,
          otpReference: registerOtp,
          tenantId: stateId,
        },
        stateId
      );
      const created = res?.UserRequest || {};
      setShowCreateModal(false);
      setRegisterOtpSent(false);
      setRegisterOtp("");
      setNewName("");
      setNewDob("");
      onCitizenVerified({
        uuid: created.uuid,
        name: created.name || newName,
        mobileNumber: created.mobileNumber || mobileNumber,
        emailId: created.emailId || "",
        userInfo: created,
      });
    } catch (err) {
      const msg = err?.response?.data?.Errors?.[0]?.message || t("CS_SOMETHING_WENT_WRONG");
      setShowToast({ error: true, label: msg });
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div>
      <CardLabel>
        {t("ADS_MOBILE_NUMBER")} <span className="check-page-link-button">*</span>
      </CardLabel>
      <div style={{ display: "flex", alignItems: "flex-start", gap: "12px", flexWrap: "nowrap" }}>
        <div style={{ flex: "0 1 400px", minWidth: "240px" }}>
          <MobileNumber
            value={mobileNumber}
            name="mobileNumber"
            placeholder={"Enter Applicant Register Mobile Number"}
            disable={isVerified}
            style={{ marginBottom: 0 }}
            onChange={(val) => {
              onMobileChange(val);
              setOtpSent(false);
              setMatchedUsers([]);
              setSelectedUser(null);
              setOtp("");
            }}
          />
        </div>
        {!isVerified ? (
          <SubmitBar
            label={t("CS_COMMON_SEND_OTP")}
            onSubmit={handleSendOtp}
            disabled={!isValidMobile || isLoading}
            style={{ width: "auto", padding: "0 20px", height: "40px", whiteSpace: "nowrap", margin: "2px 0 0 0", flexShrink: 0 }}
          />
        ) : (
          <SubmitBar
            label={t("CS_COMMON_CHANGE")}
            onSubmit={() => {
              setOtpSent(false);
              setMatchedUsers([]);
              setSelectedUser(null);
              setOtp("");
              if (onReset) onReset();
            }}
            style={{ width: "auto", padding: "0 20px", height: "40px", whiteSpace: "nowrap", margin: "2px 0 0 0", flexShrink: 0 }}
          />
        )}
      </div>

      {otpSent && matchedUsers.length > 1 && (
        <div style={{ marginTop: "12px" }}>
          <CardLabel>
            {t("CS_SELECT_USER")} <span className="check-page-link-button">*</span>
          </CardLabel>
          <Dropdown
            className="form-field"
            selected={selectedUser}
            select={setSelectedUser}
            option={matchedUsers}
            optionKey="name"
            t={t}
            placeholder={"Select"}
          />
        </div>
      )}

      {otpSent && !isVerified && (
        <div style={{ marginTop: "12px" }}>
          <CardLabel>
            {t("CORE_OTP_LABEL")} <span className="check-page-link-button">*</span>
          </CardLabel>
          <div style={{ display: "flex", alignItems: "flex-start", gap: "12px", flexWrap: "nowrap" }}>
            <OTPInput length={6} value={otp} onChange={setOtp} />
            <SubmitBar
              label={t("CS_COMMON_VERIFY")}
              onSubmit={handleVerifyOtp}
              disabled={!otp || otp.length < 6 || (matchedUsers.length > 1 && !selectedUser) || isLoading}
              style={{ width: "auto", padding: "0 20px", height: "40px", whiteSpace: "nowrap", margin: "2px 0 0 0", flexShrink: 0 }}
            />
          </div>
        </div>
      )}

      {showCreateModal && (
        <Modal
          headerBarMain={<h1 className="heading-m">{t("CS_CREATE_CITIZEN")}</h1>}
          headerBarEnd={
            <div className="icon-bg-secondary" onClick={() => { setShowCreateModal(false); setRegisterOtpSent(false); setRegisterOtp(""); }}>
              <CloseSvg />
            </div>
          }
          actionCancelLabel={t("CS_COMMON_CANCEL")}
          actionCancelOnSubmit={() => { setShowCreateModal(false); setRegisterOtpSent(false); setRegisterOtp(""); }}
          actionSaveLabel={registerOtpSent ? (t("CS_COMMON_CREATE")) : (t("CS_COMMON_SEND_OTP"))}
          actionSaveOnSubmit={registerOtpSent ? handleCreateCitizen : handleSendRegisterOtp}
          isDisabled={!newName || !newDob || isUnder18(newDob) || (registerOtpSent && (!registerOtp || registerOtp.length < 6)) || isLoading}
        >
          <Card style={{ boxShadow: "none" }}>
            <CardLabel>
              {t("CORE_COMMON_NAME")} <span className="check-page-link-button">*</span>
            </CardLabel>
            <TextInput
              t={t}
              type="text"
              name="citizenName"
              value={newName}
              placeholder="Enter Name"
              disable={registerOtpSent}
              onChange={(e) => setNewName(e.target.value)}
            />
            <CardLabel>
              {t("CORE_COMMON_DOB")} <span className="check-page-link-button">*</span>
            </CardLabel>
            <DatePicker
              date={newDob}
              max={maxDobDate}
              disabled={registerOtpSent}
              onChange={(dateStr) => setNewDob(dateStr)}
            />
            {newDob && isUnder18(newDob) && (
              <CardLabelError>{t("ERR_MINIMUM_AGE_18")}</CardLabelError>
            )}
            {registerOtpSent && (
              <div style={{ marginTop: "12px" }}>
                <CardLabel>
                  {t("CORE_OTP_LABEL")} <span className="check-page-link-button">*</span>
                </CardLabel>
                <OTPInput length={6} value={registerOtp} onChange={setRegisterOtp} />
              </div>
            )}
          </Card>
        </Modal>
      )}

      {showToast && (
        <Toast
          error={showToast.error}
          label={showToast.label}
          onClose={() => setShowToast(null)}
        />
      )}
    </div>
  );
};

export default EmployeeCitizenVerification;
