import React, { useState, useEffect, useRef } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  Card,
  CardHeader,
  CardText,
  CardLabel,
  TextInput,
  SubmitBar,
  Toast,
  Loader,
} from "@nudmcdgnpm/digit-ui-react-components";
import OtpVerify from "../verifications/OtpVerify";
import { AADHAAR_LENGTH, FAMILY_ID_LENGTH, PROFILE_ROUTES, getFamilyIdLength } from "../utils/constants";

/**
 * 
 * @description
 * Screen allowing a citizen to join an existing family group by searching via:
 * 1. Family ID (alphanumeric ID)
 * 2. Head of Family (HOF) Aadhaar Number (12 digits)
 * 
 * Flow:
 * - If searching via Aadhaar:
 *   1. Calls standard `Digit.UserService.checkAadhaarHof` service.
 *   2. Only if `res.isHof === true`, triggers `sendAadhaarOtp()`.
 *   3. If false, displays error toast and stops.
 * - If searching via Family ID: Triggers Family ID OTP directly.
 * - On entry, searches for an active JOIN draft, prefills its Family ID, and
 *   carries its draft ID through OTP verification so the wizard can restore saved data.
 * - OTP verification is repeated when resuming because OTP references are not persisted.
 * 
 * @returns {React.ReactElement} Join Existing Family search & OTP verification UI.
 */

const JoinExistingFamily = () => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const navigateRef = useRef(navigate);
  const translateRef = useRef(t);
  const draftLookupRef = useRef({ key: null, promise: null });

  navigateRef.current = navigate;
  translateRef.current = t;

  const [searchParams] = useSearchParams();
  const search = searchParams.toString();
  const requestedDraftId = searchParams.get("draftId");
  const userUuid = Digit.UserService.getUser()?.info?.uuid;
  const [familyId, setFamilyId] = useState(() => {
    try {
      const resumeDraft = JSON.parse(sessionStorage.getItem("Digit.family.resumeDraft") || "null");
      return resumeDraft?.draftId === searchParams.get("draftId") ? resumeDraft?.familyId || "" : "";
    } catch (error) {
      console.error("Unable to read Family ID draft:", error);
      return "";
    }
  });
  const [aadhaar, setAadhaar] = useState("");
  const [referenceId, setReferenceId] = useState(null);
  const [loading, setLoading] = useState(false);
  const [isFindingDraft, setIsFindingDraft] = useState(!requestedDraftId);
  const [toast, setToast] = useState(null);
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const [otpType, setOtpType] = useState(null);

  const showError = (label) => setToast({ error: true, label, id: Date.now() });

  useEffect(() => {
    if (requestedDraftId) {
      setIsFindingDraft(false);
      return undefined;
    }

    let active = true;
    setIsFindingDraft(true);
    const lookupKey = `${tenantId}:${search}`;

    if (draftLookupRef.current.key !== lookupKey) {
      draftLookupRef.current = {
        key: lookupKey,
        promise: Digit.FamilyService.searchDrafts({
          tenantId,
          businessService: "FAMILY_ID",
          moduleName: "family",
          status: "ACTIVE",
          offset: 0,
          limit: 100,
          sortBy: "lastModifiedTime",
          sortOrder: "DESC",
        }),
      };
    }

    draftLookupRef.current.promise
      .then((response) => {
        if (!active) return;
        const drafts = response?.items || response?.Drafts || [];
        const draft = drafts.find(
          (item) => item?.draftData?.flow === "JOIN" && item?.draftData?.currentMemberId === userUuid
        );
        if (!draft) return;

        const draftId = draft.draftId || draft.id;
        if (!draftId) throw new Error("Draft Service returned a Family ID draft without an identifier");

        const savedFamilyId = draft.draftData.familyId || "";
        setFamilyId(savedFamilyId);
        sessionStorage.setItem("Digit.family.resumeDraft", JSON.stringify({ ...draft.draftData, draftId }));
        const nextParams = new URLSearchParams(search);
        nextParams.set("draftId", draftId);
        setIsFindingDraft(false);
        navigateRef.current(
          `${PROFILE_ROUTES.PROFILE_JOIN_EXISTING_FAMILY}?${nextParams.toString()}`,
          { replace: true }
        );
      })
      .catch((error) => {
        if (!active) return;
        console.error("Unable to find an active Family ID join draft:", error);
        showError(
          error?.response?.data?.Errors?.[0]?.message ||
          error?.response?.data?.message ||
          translateRef.current("FAMILY_DRAFT_RESUME_FAILED")
        );
      })
      .finally(() => {
        if (active) setIsFindingDraft(false);
      });

    return () => {
      active = false;
    };
  }, [requestedDraftId, search, tenantId, userUuid]);

  const handleAadhaarChange = (e) => {
    const rawValue = e.target.value.replace(/\D/g, "").slice(0, 12);
    if (!/^\d{0,12}$/.test(rawValue)) return;
    setAadhaar(rawValue);
    setReferenceId(null); // aadhaar changed -> old OTP session is invalid
  };

  const handleFamilyIdChange = (e) => {
    const value = e.target.value.toUpperCase();
    if (/^[A-Z0-9-]*$/.test(value) && getFamilyIdLength(value) <= FAMILY_ID_LENGTH) {
      setFamilyId(value);
      setReferenceId(null);
    }
  };

  /**
   * Triggers Aadhaar OTP for HOF validation.
   */
  const sendAadhaarOtp = async () => {
    setLoading(true);
    try {
      const res = await Digit.FamilyService.sendAadhaarOtp({ aadhaarNumber: aadhaar });
      if (res?.status !== "OTP_SENT" || !res?.referenceId) throw new Error("OTP_NOT_SENT");
      setReferenceId(res.referenceId);
      setOtpType("AADHAAR");
    } catch (err) {
      console.log("error on join existing family page", err);
      showError(t("AADHAAR_OTP_SEND_FAILED"));
    } finally {
      setLoading(false);
    }
  };

  /**
   * Validates HOF status via UPYOG Digit.UserService.checkAadhaarHof service.
   * Calls sendAadhaarOtp ONLY if isHof is true.
   */
  const handleAadhaarSearch = async () => {
    setLoading(true);
    try {
      const res = await Digit.FamilyService.checkAadhaarHof({ aadhaarNumber: aadhaar, tenantId });
      if (res?.isHof) {
        await sendAadhaarOtp();
      } else {
        showError(res?.message || t("ERR_PROFILE_NOT_HOF"));
      }
    } catch (err) {
      console.log("error while checking HOF status", err);
      showError(
        t(err?.response?.data?.Errors?.[0]?.code) ||
        t("ERR_PROFILE_CHECK_HOF_FAILED")
      );
    } finally {
      setLoading(false);
    }
  };

  /**
   * Triggers Family ID OTP for family validation.
   */
  const searchFamilyById = async (familyId, tenantId) => {
    setLoading(true);
    try {
      const res = await Digit.FamilyService.sendFamilyOtp({ familyId, tenantId });
      if (!res?.isSent) throw new Error("FAMILY_NOT_FOUND");
      setReferenceId(res.referenceId);
      setOtpType("FAMILY_ID");
    } catch (err) {
      console.log("error on join existing family page", err);
      showError(err?.response?.data?.Errors?.[0]?.message || t("PROFILE_FAMILY_NOT_FOUND"));
    } finally {
      setLoading(false);
    }
  };

  const handleSearch = () => (aadhaar ? handleAadhaarSearch() : searchFamilyById(familyId, tenantId));

  /**
   * Handler executed when OTP is successfully verified.
   */
  const handleVerified = (res) => {
    const verifiedData =
      otpType === "FAMILY_ID"
        ? { consentToken: res.consentToken, familyId: res.family?.familyId, family: res.family }
        : res;

    // Persist verified family context so it survives tab navigations in createfamilyconfig
    const joinData = {
      verifiedData,
      familyId: verifiedData?.familyId || familyId,
      isJoinFlow: true,
      draftId: requestedDraftId || undefined,
    };
    sessionStorage.setItem("Digit.family.joinData", JSON.stringify(joinData));

    // Redirect to Create Family multi-step flow starting at profileDetails
    const draftQuery = requestedDraftId ? `&draftId=${encodeURIComponent(requestedDraftId)}` : "";
    navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/info?flow=join${draftQuery}`);
  };

  const canSearch = aadhaar.length === AADHAAR_LENGTH || getFamilyIdLength(familyId) === FAMILY_ID_LENGTH;

  return (
    <React.Fragment>
      <Card>
        <CardHeader>{t("PROFILE_JOIN_A_FAMILY")}</CardHeader>
        <CardText>{t("PROFILE_JOIN_FAMILY_SUBHEADER")}</CardText>

        <CardLabel>{t("CORE_COMMON_FAMILY_ID")}</CardLabel>
        <TextInput
          name="familyId"
          value={familyId}
          onChange={handleFamilyIdChange}
          disable={!!aadhaar || isFindingDraft}
          placeholder={t("PROFILE_ENTER_FAMILY_ID")}
        />

        <CardText>{t("OR")}</CardText>

        <CardLabel>{t("CORE_COMMON_AADHAR_NUMBER_HOF")}</CardLabel>
        <TextInput
          type="tel"
          name="aadhaar"
          value={aadhaar.replace(/(\d{4})(?=\d)/g, "$1 ")}
          onChange={handleAadhaarChange}
          disable={!!familyId || isFindingDraft}
          placeholder={t("PROFILE_ENTER_AADHAAR")}
        />

        {isFindingDraft && <Loader />}
        <SubmitBar label={t("COMMON_SEARCH")} onSubmit={handleSearch} disabled={!canSearch || loading || isFindingDraft} />

        {referenceId && (
          <OtpVerify
            type={otpType}
            referenceId={referenceId}
            userUuid={userUuid}
            familyId={familyId}
            onVerified={handleVerified}
            onError={showError}
            tenantId={tenantId}
          />
        )}
      </Card>

      {toast && <Toast key={toast.id} error={toast.error} label={toast.label} duration={5000} onClose={() => setToast(null)} />}
    </React.Fragment>
  );
};

export default JoinExistingFamily;