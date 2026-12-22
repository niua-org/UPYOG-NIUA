/**
 * 
 * @description
 * Standardized review and submission screen for joining an existing family.
 * 
 * Features:
 * - Displays verified Head of Family (HOF) information in a structured `StatusTable`.
 * - Categorizes and presents Applicant details into 4 clean, distinct sections:
 *   1. Personal Details (including selected Relationship with HOF)
 *   2. Minimal Property Details (Locality Type, Property ID / Address, Property Type)
 *   3. Minimal Income Details (Occupation, Annual Income, Tax ID Type & Number)
 *   4. Minimal Vehicle Details (Vehicle Type, Vehicle Number, Purchase Year)
 * - Single set of View (eye) & Edit (pencil) buttons in the top applicant header.
 * - Submits `Digit.UserService.joinFamily` request with the working backend payload.
 * - Navigates to `FAMILY_JOINED` on successful submission.
 * 
 * @returns {React.ReactElement} Formatted Found Family review & Join Family action UI.
 */

import React, { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useSearchParams } from "react-router-dom";
import {
  Card,
  CardHeader,
  StatusTable,
  Row,
  SubmitBar,
  Loader,
  Toast,
  ViewsIcon,
  EditIcon,
} from "@nudmcdgnpm/digit-ui-react-components";
import { getFamilyHeadFields, getPersonalFields, useProfileUser, withValues } from "../utils";
import { PROFILE_ROUTES } from "../utils/constants";
import { buildJoinFamilyPayload } from "../utils/payloads";

const FoundFamily = () => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const locationState = location.state || {};
  const getProfileDetailsUrl = (mode) => {
    const params = new URLSearchParams(searchParams);
    params.set("flow", "join");
    if (mode) params.set("mode", mode);
    else params.delete("mode");
    const query = params.toString();
    return `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails${query ? `?${query}` : ""}`;
  };

  // Retrieve cached join session state from sessionStorage as fallback
  const storedJoinData = useMemo(() => {
    try {
      return JSON.parse(sessionStorage.getItem("Digit.family.joinData") || "null");
    } catch {
      return null;
    }
  }, []);

  const verifiedData = locationState.verifiedData || storedJoinData?.verifiedData;
  const familyId = locationState.familyId || storedJoinData?.familyId || verifiedData?.familyId;

  const { user, loading } = useProfileUser();
  const [submitting, setSubmitting] = useState(false);
  const [toast, setToast] = useState(null);

  // Retrieve applicant's filled multi-step form data from sessionStorage
  const userUuid = Digit.UserService.getUser()?.info?.uuid;
  const [allParams] = Digit.Hooks.useSessionStorage("Family_Details", {});
  const applicantParams = allParams?.[userUuid] || {};

  const profileDetails = applicantParams.profileDetails || {};

  const showError = (label) => setToast({ error: true, label, id: Date.now() });

  // Direct relationship code extraction from CreateProfile step
  const relationship = profileDetails.relationshipWithHof;
  const relationshipCode = relationship?.code || relationship;

  // View entire form in read-only mode
  const handleViewApplicant = () => {
    navigate(getProfileDetailsUrl("view"));
  };

  // Edit form starting from personal details step
  const handleEditApplicant = () => {
    navigate(getProfileDetailsUrl());
  };

  // Head of family display summary fields
  const familyHeadFields = useMemo(() => getFamilyHeadFields(verifiedData, t), [verifiedData, t]);

  // Applicant personal fields including selected relationship with HOF
  const applicantFields = useMemo(() => {
    const baseFields = user ? getPersonalFields(user) : [];
    if (relationship) {
      baseFields.push([
        "CORE_RELATIONSHIP_WITH_HEAD",
        t(relationship?.code || relationship?.name || relationship),
      ]);
    }
    return baseFields;
  }, [user, relationship, t]);


  if (!verifiedData) {
    return (
      <Card>
        <CardHeader>{t("PROFILE_FOUND_FAMILY")}</CardHeader>
        <div className="profile-message">{t("PROFILE_FAMILY_NOT_FOUND")}</div>
      </Card>
    );
  }


  /**
  * Dispatches the Join Family API call using the new contract payload.
  */
  const handleJoin = async () => {
    setSubmitting(true);
    try {
      const payload = buildJoinFamilyPayload({
        familyId: verifiedData?.familyId || familyId,
        tenantId,
        applicantUserUuid: userUuid,
        verifiedData,
        applicantParams,
        relationshipCode,
        user,
      });

      const res = await Digit.FamilyService.joinFamily(payload);

      if (res?.JoinRequest?.status !== "JOINED") throw new Error("JOIN_FAILED");

      sessionStorage.removeItem("Digit.family.joinData");

      navigate(PROFILE_ROUTES.FAMILY_JOINED, {
        replace: true,
        state: {
          familyId: verifiedData?.familyId || familyId,
          joinData: {
            familyId: verifiedData?.familyId || familyId,
            tenantId,
            applicationDate: Date.now(),
            applicantUserUuid: userUuid,
            status: res.JoinRequest.status,
          },
        },
      });
    } catch (err) {
      console.log("error on join family page", err);
      showError(err?.response?.data?.Errors?.[0]?.message || t("PROFILE_JOIN_FAMILY_FAILED"));
      setSubmitting(false);
    }
  };

  return (
    <React.Fragment>
      {/* 1. Found Family / Head of Family Card */}
      <Card>
        <CardHeader style={{ fontSize: "24px", marginBottom: "16px" }}>
          {t("PROFILE_FOUND_FAMILY")}
        </CardHeader>
        <div className="found-family-section-box">
          <StatusTable>
            {familyHeadFields.map(([key, val], idx) => (
              <Row key={idx} label={t(key)} text={val || t("PROFILE_NOT_APPLICABLE")} />
            ))}
          </StatusTable>
        </div>
      </Card>

      {/* 2. Applicant Review Details Card */}
      <Card>
        {/* Main Header with View and Edit Buttons */}
        <div className="found-family-header-wrap">
          <CardHeader style={{ fontSize: "24px", margin: 0 }}>
            {t("PROFILE_APPLICANT_DETAILS")}
          </CardHeader>
          <div className="found-family-actions-wrap">
            <button
              type="button"
              className="found-family-action-btn"
              title={t("CORE_COMMON_VIEW")}
              onClick={handleViewApplicant}
            >
              <ViewsIcon />
              <span>{t("CORE_COMMON_VIEW")}</span>
            </button>
            <button
              type="button"
              className="found-family-action-btn"
              title={t("CORE_COMMON_EDIT")}
              onClick={handleEditApplicant}
            >
              <EditIcon />
              <span>{t("CORE_COMMON_EDIT")}</span>
            </button>
          </div>
        </div>

        {/* Section A: Personal Details */}
        <div className="found-family-section-box">
          <div className="found-family-section-title">
            <span>{t("CORE_COMMON_PROFILE_PERSONAL_DETAILS")}</span>
          </div>
          {loading ? (
            <Loader />
          ) : (
            <StatusTable>
              {applicantFields.map(([key, val], idx) => (
                <Row key={idx} label={t(key)} text={val || t("PROFILE_NOT_APPLICABLE")} />
              ))}
            </StatusTable>
          )}
        </div>
        <SubmitBar
          label={t("PROFILE_JOIN_FAMILY")}
          onSubmit={handleJoin}
          disabled={submitting}
        />
      </Card>

      {toast && <Toast key={toast.id} error={toast.error} label={toast.label} duration={5000} onClose={() => setToast(null)} />}
    </React.Fragment>
  );
};

export default FoundFamily;