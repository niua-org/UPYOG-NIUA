import React, { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import { getFamilyMembers } from "../utils";
import { buildCreateFamilyPayload } from "../utils/payloads";
import { FamilyMemberDetailsContent } from "./FamilyCheckPage";

const getPdfServiceErrorMessage = (data) => {
  let responseData = data;
  if (data instanceof ArrayBuffer || ArrayBuffer.isView(data)) {
    responseData = new TextDecoder().decode(data);
  }

  if (typeof responseData === "string") {
    try {
      responseData = JSON.parse(responseData);
    } catch {
      return responseData.trim();
    }
  }

  return (
    responseData?.message ||
    responseData?.Errors?.map((error) => error.message).filter(Boolean).join(", ") ||
    ""
  );
};

/**
 * Displays saved details for each family member and generates the printable
 * family certificate preview.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration.
 * @param {Function} props.onSelect - Advances the wizard to the next step.
 * @param {Object} props.formData - Current wizard data, including the active member's details.
 * @returns {React.ReactElement} Family details preview step.
 */
const FamilyPreviewDetails = ({ config, onSelect, formData }) => {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const [previewUrl, setPreviewUrl] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const memberParam = searchParams.get("member");
  const loggedInUuid = Digit.UserService.getUser()?.info?.uuid;
  const currentMemberUuid = memberParam || loggedInUuid;
  const familyDetails = Digit.SessionStorage.get("Family_Details") || {};
  const members = getFamilyMembers();
  if (currentMemberUuid && !members.some((member) => member.userUuid === currentMemberUuid)) {
    const profileDetails = formData?.profileDetails || {};
    members.push({
      userUuid: currentMemberUuid,
      name: profileDetails.name || "",
      relationshipWithHead: profileDetails.relationshipWithHof?.code || profileDetails.relationshipWithHof || "",
      isHead: !members.some((member) => member.isHead) && currentMemberUuid === loggedInUuid,
    });
  }
  if (!members.length && loggedInUuid) {
    const currentUser = Digit.UserService.getUser()?.info;
    members.push({
      userUuid: loggedInUuid,
      name: currentUser?.name || "",
      relationshipWithHead: "SELF",
      isHead: true,
    });
  }
  const detailsByMember = {
    ...familyDetails,
    ...(currentMemberUuid && {
      [currentMemberUuid]: {
        ...(familyDetails[currentMemberUuid] || {}),
        ...formData,
      },
    }),
  };

  useEffect(() => {
    let cancelled = false;

    const loadPreview = async () => {
      setLoading(true);
      setError("");
      setPreviewUrl("");

      try {
        const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
        const currentUserUuid = Digit.UserService.getUser()?.info?.uuid;
        const currentMemberDetails = {
          ...(familyDetails[currentMemberUuid] || {}),
          ...formData,
        };
        const selectedHeadUuid =
          members.find((member) => member.isHead)?.userUuid ||
          members.find((member) => member.userUuid === currentUserUuid)?.userUuid ||
          members[0]?.userUuid;
        const previewFamilyDetails = {
          ...familyDetails,
          ...(currentMemberUuid && { [currentMemberUuid]: currentMemberDetails }),
        };
        const familyPayload = buildCreateFamilyPayload({
          membersList: members,
          tenantId,
          selectedHeadUuid,
          familyDetails: previewFamilyDetails,
        });
        const pdfPayload = { Family: familyPayload.Family };
        const response = await Digit.PaymentService.generatePdfNoSave(
          tenantId,
          pdfPayload,
          "family-preview"
        );
        const pdfBytes = new Uint8Array(response?.data || 0);
        if (pdfBytes.length < 4 || String.fromCharCode(...pdfBytes.slice(0, 4)) !== "%PDF") {
          throw new Error(
            getPdfServiceErrorMessage(response?.data) || "The preview service response was not a PDF."
          );
        }
        const url = URL.createObjectURL(new Blob([response.data], { type: "application/pdf" }));
        if (!cancelled) setPreviewUrl(url);
      } catch (previewError) {
        const serviceError =
          getPdfServiceErrorMessage(previewError?.response?.data) || previewError?.message;
        console.error(
          "Unable to generate family certificate preview:",
          serviceError || previewError
        );
        if (!cancelled) {
          const fallback = t("FAMILY_PREVIEW_FAILED", {
            defaultValue: "Unable to load the family certificate preview.",
          });
          setError(serviceError ? `${fallback} ${serviceError}` : fallback);
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    loadPreview();
    return () => {
      cancelled = true;
    };
  }, [formData, memberParam, t]);

  const handlePrint = () => {
    if (previewUrl) window.open(previewUrl, "_blank", "noopener,noreferrer");
  };

  return (
    <Card>
      <CardHeader>{t("FAMILY_MEMBER_DETAILS", { defaultValue: "Family member Details" })}</CardHeader>
      <button
        type="button"
        onClick={handlePrint}
        disabled={!previewUrl || loading}
        style={{
          display: "flex",
          alignItems: "center",
          gap: 10,
          margin: "0 0 20px auto",
          padding: "10px 18px",
          border: 0,
          borderRadius: 4,
          backgroundColor: "#5a1166",
          color: "#fff",
          font: "inherit",
          fontWeight: 600,
          cursor: previewUrl && !loading ? "pointer" : "not-allowed",
          opacity: previewUrl && !loading ? 1 : 0.6,
        }}
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"
          strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <polyline points="6 9 6 2 18 2 18 9" />
          <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
          <rect x="6" y="14" width="12" height="8" />
        </svg>
        {t("FAMILY_PRINT_PREVIEW", { defaultValue: "Print Preview" })}
      </button>
      {loading && <Loader />}
      {error && <p role="alert">{error}</p>}
      {members.map((member, index) => {
        const memberFormData = detailsByMember[member.userUuid] || {};
        const profile = memberFormData.profileDetails || {};
        const memberName = member.name || profile.name || [profile.firstName, profile.lastName].filter(Boolean).join(" ");
        const title = memberName ? `${index + 1}. ${memberName}` : `${t("FAMILY_MEMBER_ADDED_TITLE")} ${index + 1}`;

        return (
          <div className="check-page-section-card" key={member.userUuid || index}>
            <MemberDetailsAccordion title={title} defaultExpanded>
              <FamilyMemberDetailsContent formData={memberFormData} />
            </MemberDetailsAccordion>
          </div>
        );
      })}
      <SubmitBar
        label={t("COMMON_SAVE_NEXT")}
        onSubmit={() => onSelect(config.key, {})}
      />
    </Card>
  );
};

const MemberDetailsAccordion = ({ title, children, defaultExpanded = false }) => {
  const [expanded, setExpanded] = useState(defaultExpanded);

  return (
    <>
      <div
        className="check-page-section-header"
        onClick={() => setExpanded((current) => !current)}
        onKeyDown={(event) => {
          if (event.key === "Enter" || event.key === " ") {
            event.preventDefault();
            setExpanded((current) => !current);
          }
        }}
        role="button"
        tabIndex={0}
        aria-expanded={expanded}
      >
        <div className="check-page-section-header-left">
          <span className="app-details-section-accent-bar" />
          <span className="check-page-section-title">{title}</span>
        </div>
        <svg
          className={`family-member-chevron${expanded ? " expanded" : ""}`}
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2.5"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <polyline points="6 9 12 15 18 9" />
        </svg>
      </div>
      {expanded && <div className="check-page-section-body">{children}</div>}
    </>
  );
};

export default FamilyPreviewDetails;
