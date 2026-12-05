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
import { useLocation } from "react-router-dom";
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
  const locationState = useLocation().state || {};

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
  const propertyDetails = applicantParams.property || {};
  const incomeDetails = applicantParams.income || {};
  const vehicleDetails = applicantParams.vehicles || {};

  const showError = (label) => setToast({ error: true, label });

  // Direct relationship code extraction from CreateProfile step
  const relationship = profileDetails.relationshipWithHof;
  const relationshipCode = relationship?.code || relationship;

  // View entire form in read-only mode
  const handleViewApplicant = () => {
    navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?flow=join&mode=view`);
  };

  // Edit form starting from personal details step
  const handleEditApplicant = () => {
    navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?flow=join`);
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

  // Minimal Property details summary
  const propertyFields = useMemo(() => {
    if (!propertyDetails || Object.keys(propertyDetails).length === 0) return [];
    const isUrban = propertyDetails.localityType === "URBAN";

    const pairs = [
      ["PROFILE_LOCALITY_TYPE", propertyDetails.localityType ? t(`${propertyDetails.localityType}`) : null],
      isUrban
        ? ["PROFILE_PROPERTY_ID", propertyDetails?.propertiesPortfolio?.[0]?.propertyId]
        : ["PROFILE_GRAM_PANCHAYAT", propertyDetails?.propertiesPortfolio?.[0]?.gramPanchayat?.name || propertyDetails?.propertiesPortfolio?.[0]?.gramPanchayat],
      isUrban
        ? ["PROFILE_PROPERTY_LOCATION", propertyDetails?.propertiesPortfolio?.[0]?.propertyAddress]
        : ["PROFILE_VILLAGE", propertyDetails?.propertiesPortfolio?.[0]?.village?.name || propertyDetails?.propertiesPortfolio?.[0]?.village],
      !isUrban
        ? ["PROFILE_PROPERTY_TYPE", propertyDetails?.propertiesPortfolio?.[0]?.propertyType?.code || propertyDetails?.propertiesPortfolio?.[0]?.propertyType?.name || propertyDetails?.propertiesPortfolio?.[0]?.propertyType]
        : null,
      !isUrban
        ? ["COMMON_ADDRESS", propertyDetails?.propertiesPortfolio?.[0]?.propertyAddress]
        : null,
    ].filter(Boolean);

    return withValues(pairs);
  }, [propertyDetails, t]);

  // Minimal Income details summary (supports multiple income entries)
  const incomeItems = useMemo(() => {
    if (!incomeDetails || incomeDetails.hasIncomeSource === "No") return [];
    const list =
      Array.isArray(incomeDetails.incomeList) && incomeDetails.incomeList.length > 0
        ? incomeDetails.incomeList
        : incomeDetails.annualIncome || incomeDetails.occupation
          ? [incomeDetails]
          : [];

    return list.map((inc, index) => {
      const pairs = [
        [
          "PROFILE_OCCUPATION",
          inc.occupation
            ? t(inc.occupation?.i18nKey || inc.occupation?.code || inc.occupation?.name || inc.occupation)
            : null,
        ],
        ["PROFILE_ANNUAL_INCOME", inc.annualIncome ? `₹ ${inc.annualIncome}` : null],
        ["PROFILE_TAX_ID_TYPE", inc.taxIdType?.code || inc.taxIdType?.name || inc.taxIdType],
        ["PROFILE_TAX_ID_NUMBER", inc.taxIdNumber],
      ].filter(Boolean);

      return {
        title: `${t("PROFILE_INCOME")} ${index + 1}`,
        fields: withValues(pairs),
      };
    });
  }, [incomeDetails, t]);

  // Minimal Vehicle details summary
  const vehicleItems = useMemo(() => {
    if (!vehicleDetails || vehicleDetails.hasVehicle === "No") return [];
    const list =
      Array.isArray(vehicleDetails.vehicleList) && vehicleDetails.vehicleList.length > 0
        ? vehicleDetails.vehicleList
        : vehicleDetails.vehicleNo
          ? [vehicleDetails]
          : [];

    return list.map((veh, index) => {
      const pairs = [
        [
          "PROFILE_VEHICLE_TYPE",
          veh.vehicleType
            ? t(veh.vehicleType?.i18nKey || veh.vehicleType?.code || veh.vehicleType?.name || veh.vehicleType)
            : null,
        ],
        ["PROFILE_VEHICLE_NO", veh.vehicleNo],
        ["PROFILE_VEHICLE_PURCHASE_YEAR", veh.purchaseYear],
      ].filter(Boolean);

      return {
        title: `${t("PROFILE_VEHICLE")} ${index + 1}`,
        fields: withValues(pairs),
      };
    });
  }, [vehicleDetails, t]);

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
              <Row key={idx} label={t(key)} text={val || "NA"} />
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
                <Row key={idx} label={t(key)} text={val || "NA"} />
              ))}
            </StatusTable>
          )}
        </div>

        {/* Section B: Property Details */}
        {propertyFields.length > 0 && (
          <div className="found-family-section-box">
            <div className="found-family-section-title">
              <span>{t("ES_TITILE_PROPERTY_DETAILS")}</span>
            </div>
            <StatusTable>
              {propertyFields.map(([key, val], idx) => (
                <Row key={idx} label={t(key)} text={val || "NA"} />
              ))}
            </StatusTable>
          </div>
        )}

        {/* Section C: Income Details */}
        {incomeItems.length > 0 && (
          <div className="found-family-section-box">
            <div className="found-family-section-title">
              <span>{t("ES_TITLE_INCOME_DETAILS")}</span>
            </div>
            {incomeItems.map((inc, index) => (
              <div key={index} style={{ marginBottom: index < incomeItems.length - 1 ? "16px" : 0 }}>
                {incomeItems.length > 1 && (
                  <div style={{ fontSize: "15px", fontWeight: "600", marginBottom: "8px", color: "#505A5F" }}>
                    {inc.title}
                  </div>
                )}
                <StatusTable>
                  {inc.fields.map(([key, val], idx) => (
                    <Row key={idx} label={t(key)} text={val || "NA"} />
                  ))}
                </StatusTable>
              </div>
            ))}
          </div>
        )}

        {/* Section D: Vehicle Details */}
        {vehicleItems.length > 0 && (
          <div className="found-family-section-box">
            <div className="found-family-section-title">
              <span>{t("ES_TITLE_VEHICLE_DETAILS")}</span>
            </div>
            {vehicleItems.map((veh, index) => (
              <div key={index} style={{ marginBottom: index < vehicleItems.length - 1 ? "16px" : 0 }}>
                {vehicleItems.length > 1 && (
                  <div style={{ fontSize: "15px", fontWeight: "600", marginBottom: "8px", color: "#505A5F" }}>
                    {veh.title}
                  </div>
                )}
                <StatusTable>
                  {veh.fields.map(([key, val], idx) => (
                    <Row key={idx} label={t(key)} text={val || "NA"} />
                  ))}
                </StatusTable>
              </div>
            ))}
          </div>
        )}

        <SubmitBar
          label={t("PROFILE_JOIN_FAMILY")}
          onSubmit={handleJoin}
          disabled={submitting}
        />
      </Card>

      {toast && <Toast error={toast.error} label={toast.label} onClose={() => setToast(null)} />}
    </React.Fragment>
  );
};

export default FoundFamily;