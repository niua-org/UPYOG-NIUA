import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { Card, CardHeader, CheckBox, Loader, SubmitBar, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { clearFamilyMembers, getFamilyMembers } from "../utils";
import { buildCreateFamilyPayload } from "../utils/payloads";
import { PROFILE_ROUTES } from "../utils/constants";

/**
 * Confirms the applicant's declaration and creates the family record after the
 * family members and required self-attested application form are available. Can
 * render as a standalone step or within the unified Preview page.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration containing the header and submit label.
 * @param {Object} props.formData - Wizard data containing the uploaded self-attested application form.
 * @param {boolean} [props.embedded=false] - Omits the standalone prerequisite redirect and wraps content for Preview when true.
 * @returns {React.ReactElement} Declaration and family submission section.
 */
const SubmitFamily = ({ config, formData, embedded = false }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [searchParams] = useSearchParams();
  const members = getFamilyMembers();
  const [agree, setAgree] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [toast, setToast] = useState(null);
  const certificate = formData?.selfAttested?.certificate;
  const selectedHeadUuid = members.find((member) => member.isHead)?.userUuid || members[0]?.userUuid;
  const missingMembers = members.length === 0;
  const missingCertificate = !certificate?.fileStoreId;
  const search = searchParams.toString();

  useEffect(() => {
    if (embedded) return;
    if (missingMembers || missingCertificate) {
      const step = missingMembers ? "familyMembers" : "selfAttested";
      const query = search ? `?${search}` : "";
      navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/${step}${query}`, { replace: true });
    }
  }, [embedded, missingMembers, missingCertificate, navigate, search]);

  const handleSubmit = async () => {
    if (submitting || !agree || missingCertificate || missingMembers || !selectedHeadUuid) return;

    const unassignedMember = members.find((member) => member.userUuid !== selectedHeadUuid && !member.relationshipWithHead);
    if (unassignedMember) {
      setToast({ type: "error", message: t("ERR_SELECT_RELATIONSHIP_FOR_ALL"), id: Date.now() });
      return;
    }

    setSubmitting(true);
    try {
      const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
      const familyDetails = Digit.SessionStorage.get("Family_Details") || {};
      const payload = buildCreateFamilyPayload({
        membersList: members,
        tenantId,
        selectedHeadUuid,
        familyDetails,
      });
      payload.Family.documents = [
        ...(payload.Family.documents || []),
        {
          ownerType: "FAMILY",
          tenantId,
          documentType: "SELF_ATTESTED_CERTIFICATE",
          filestoreId: certificate.fileStoreId,
          active: true,
        },
      ];

      const response = await Digit.FamilyService.createFamily(payload, tenantId);
      const createdFamilyId = response?.Families?.[0]?.familyId;
      if (!createdFamilyId) {
        throw new Error(t("ERR_FAMILY_ID_NOT_GENERATED"));
      }
      const acknowledgement = {
        familyId: createdFamilyId,
        tenantId,
        applicationDate: Date.now(),
        applicantUserUuid: selectedHeadUuid,
        members: members.map((member) => {
          const memberDetails = familyDetails[member.userUuid] || {};
          const profileDetails = memberDetails.profileDetails || {};
          const property = memberDetails.property || {};
          return {
            name: member.name || profileDetails.name,
            mobileNumber: member.mobileNumber || profileDetails.mobileNumber,
            emailId: profileDetails.emailId,
            relationshipWithHead: member.relationshipWithHead || profileDetails.relationshipWithHof?.code,
            isHead: member.userUuid === selectedHeadUuid,
            profileDetails: { ...profileDetails },
            income: { ...(memberDetails.income || {}) },
            vehicles: { ...(memberDetails.vehicles || {}) },
            otherDetails: { ...(memberDetails.otherDetails || {}) },
            property: {
              ...property,
              noProperty: property.noProperty,
              propertiesPortfolio: (property.propertiesPortfolio || []).map((item) => ({ ...item })),
            },
          };
        }),
      };
      Digit.SessionStorage.set("PPP_FAMILY_CREATE_ACKNOWLEDGEMENT", acknowledgement);

      clearFamilyMembers();
      Digit.SessionStorage.del("Family_Details");
      try {
        sessionStorage.removeItem("Digit.family.verifiedMember");
        sessionStorage.removeItem("Digit.family.aadhaarLast4");
        sessionStorage.removeItem("Digit.family.cleanAadhaar");
        sessionStorage.removeItem("Digit.family.maskedMobile");
        sessionStorage.removeItem("Digit.family.resumeDraft");
      } catch (storageError) {
        console.error("Error clearing temporary session keys:", storageError);
      }

      navigate(PROFILE_ROUTES.FAMILY_CREATED, {
        replace: true,
        state: { familyId: createdFamilyId, acknowledgement },
      });
    } catch (error) {
      setToast({
        type: "error",
        message: error?.response?.data?.Errors?.[0]?.message || error?.message || t("ERR_FAILED_TO_CREATE_FAMILY_ID"),
        id: Date.now(),
      });
    } finally {
      setSubmitting(false);
    }
  };

  if (!embedded && (missingMembers || missingCertificate)) return <Loader />;

  const content = (
    <>
      {!embedded && <CardHeader>{t(config?.texts?.header || "FAMILY_SUBMIT_FORM")}</CardHeader>}
      <CheckBox
        label={t("FAMILY_FINAL_DECLARATION_MESSAGE")}
        onChange={(event) => setAgree(event.target.checked)}
        checked={agree}
        styles={{ height: "auto" }}
      />
      <SubmitBar
        label={t(config?.texts?.submitBarLabel || "CREATE_FAMILY_ID_BTN")}
        onSubmit={handleSubmit}
        disabled={submitting || !agree || !certificate?.fileStoreId || !selectedHeadUuid}
      />
      {submitting && <Loader />}
      {toast && (
        <div className="profile-toast-container">
          <Toast
            key={toast.id}
            error={toast.type === "error"}
            label={toast.message}
            duration={5000}
            onClose={() => setToast(null)}
          />
        </div>
      )}
    </>
  );

  return embedded ? (
    <div className="family-preview-embedded-card">{content}</div>
  ) : (
    <Card>{content}</Card>
  );
};

export default SubmitFamily;
