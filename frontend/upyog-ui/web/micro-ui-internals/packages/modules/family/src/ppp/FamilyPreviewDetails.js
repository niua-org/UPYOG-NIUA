import React, { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, Loader, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import { getFamilyMembers } from "../utils";
import { buildCreateFamilyPayload } from "../utils/payloads";
import { FamilyMemberDetailsContent } from "./FamilyCheckPage";

/**
 * Extracts the first useful error message from a PDF service response body.
 *
 * @param {string|ArrayBuffer|ArrayBufferView|Object} data - Raw response body or parsed error payload.
 * @returns {string} The response's error message, or an empty string when none is available.
 */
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
  const [loading, setLoading] = useState(false);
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

  const handlePreview = async () => {
    if (loading) return;
    if (previewUrl) {
      window.open(previewUrl, "_blank");
      return;
    }

    const previewWindow = window.open("about:blank", "_blank");
    if (!previewWindow) {
      setError(t("FAMILY_PREVIEW_POPUP_BLOCKED"));
      return;
    }

    setLoading(true);
    setError("");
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
      const response = await Digit.PaymentService.generatePdf(
        tenantId,
        { Family: familyPayload.Family },
        "family-preview"
      );
      const fileStoreId = response?.filestoreIds?.[0];
      if (!fileStoreId) {
        throw new Error(
          getPdfServiceErrorMessage(response) || t("FAMILY_PREVIEW_FAILED")
        );
      }

      const fileStoreUrls = await Digit.PaymentService.printReciept(tenantId, {
        fileStoreIds: fileStoreId,
      });
      const url = fileStoreUrls?.[fileStoreId];
      if (!url) throw new Error(t("FAILED_PREVIEW_URL_RETRIEVE"));
      setPreviewUrl(url);
      previewWindow.location.href = url;
    } catch (previewError) {
      previewWindow.close();
      const serviceError =
        getPdfServiceErrorMessage(previewError?.response?.data) || previewError?.message;
      console.error(
        "Unable to generate family certificate preview:",
        serviceError || previewError
      );
      const fallback = t("FAMILY_PREVIEW_FAILED");
      setError(serviceError ? `${fallback} ${serviceError}` : fallback);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Card>
      <CardHeader>{t("FAMILY_MEMBER_DETAILS")}</CardHeader>
      <button
        type="button"
        onClick={handlePreview}
        disabled={loading}
        className="family-preview-print-button"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"
          strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <polyline points="6 9 6 2 18 2 18 9" />
          <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
          <rect x="6" y="14" width="12" height="8" />
        </svg>
        {t("FAMILY_PRINT_PREVIEW")}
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

/**
 * Renders an expandable member-details section with a title and its content.
 *
 * @param {Object} props
 * @param {string} props.title - Member name or fallback title shown in the section header.
 * @param {React.ReactNode} props.children - Member details displayed when expanded.
 * @param {boolean} [props.defaultExpanded=false] - Whether the section starts expanded.
 * @returns {React.ReactElement} Expandable member-details accordion.
 */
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
