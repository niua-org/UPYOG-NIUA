import React, { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Card, DeleteIcon, EditIcon, Loader, ViewsIcon } from "@nudmcdgnpm/digit-ui-react-components";
import { getFamilyMembers, setFamilyMembers } from "../utils";
import { buildCreateFamilyPayload } from "../utils/payloads";
import { FamilyMemberDetailsContent } from "./FamilyCheckPage";
import FamilySelfAttested from "./FamilySelfAttested";
import SubmitFamily from "./SubmitFamily";
import AadhaarVerificationModal from "../verifications/AadhaarVerificationModal";
import { PROFILE_ROUTES } from "../utils/constants";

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
 * Unified Create Family Preview page. Displays saved details for each family
 * member, generates the printable family form, collects the signed self-attested
 * form, and provides the final family-submission section.
 *
 * @param {Object} props
 * @param {Object} props.formData - Current wizard data, including the active member's details and uploaded certificate.
 * @param {Function} props.onUpdate - Persists self-attested upload changes in wizard form state.
 * @returns {React.ReactElement} Combined family review, form preview, upload, and submission page.
 */
const FamilyPreviewDetails = ({ formData, onUpdate }) => {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const navigate = Digit.Hooks.useCustomNavigate();
  const isViewMode = searchParams.get("mode") === "view";
  const [previewUrl, setPreviewUrl] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [showAddMemberModal, setShowAddMemberModal] = useState(false);

  const memberParam = searchParams.get("member");
  const loggedInUuid = Digit.UserService.getUser()?.info?.uuid;
  const currentMemberUuid = memberParam || loggedInUuid;
  const familyDetails = Digit.SessionStorage.get("Family_Details") || {};
  const [members, setMembers] = useState(() => {
    const stagedMembers = getFamilyMembers();
    if (currentMemberUuid && !stagedMembers.some((member) => member.userUuid === currentMemberUuid)) {
      const profileDetails = formData?.profileDetails || {};
      stagedMembers.push({
        userUuid: currentMemberUuid,
        name: profileDetails.name || "",
        relationshipWithHead: profileDetails.relationshipWithHof?.code || profileDetails.relationshipWithHof || "",
        isHead: !stagedMembers.some((member) => member.isHead) && currentMemberUuid === loggedInUuid,
      });
    }
    if (!stagedMembers.length && loggedInUuid) {
      const currentUser = Digit.UserService.getUser()?.info;
      stagedMembers.push({
        userUuid: loggedInUuid,
        name: currentUser?.name || "",
        relationshipWithHead: "SELF",
        isHead: true,
      });
    }
    if (stagedMembers.length && !stagedMembers.some((member) => member.isHead)) {
      const defaultHeadUuid = stagedMembers.find((member) => member.userUuid === loggedInUuid)?.userUuid || stagedMembers[0].userUuid;
      stagedMembers.forEach((member) => {
        member.isHead = member.userUuid === defaultHeadUuid;
      });
    }
    setFamilyMembers(stagedMembers);
    return stagedMembers;
  });
  const selectedHeadUuid = members.find((member) => member.isHead)?.userUuid || members[0]?.userUuid || loggedInUuid;
  const detailsByMember = {
    ...familyDetails,
    ...(currentMemberUuid && {
      [currentMemberUuid]: {
        ...(familyDetails[currentMemberUuid] || {}),
        ...formData,
      },
    }),
  };

  const handleRemoveMember = (userUuid) => {
    const remaining = members.filter((member) => member.userUuid !== userUuid);
    const nextHeadUuid = userUuid === selectedHeadUuid
      ? remaining.find((member) => member.userUuid === loggedInUuid)?.userUuid || remaining[0]?.userUuid
      : selectedHeadUuid;
    const updatedMembers = remaining.map((member) => ({ ...member, isHead: member.userUuid === nextHeadUuid }));
    setMembers(updatedMembers);
    setFamilyMembers(updatedMembers);
  };

  const handleViewMember = (member) => {
    const isApplicant = member.userUuid === loggedInUuid;
    navigate(
      isApplicant
        ? `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?mode=view`
        : `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?member=${member.userUuid}&mode=view`
    );
  };

  const handleEditMember = (member) => {
    const isApplicant = member.userUuid === loggedInUuid;
    navigate(
      isApplicant
        ? `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails`
        : `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?member=${member.userUuid}`
    );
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
      const previewHeadUuid = selectedHeadUuid ||
        members.find((member) => member.userUuid === currentUserUuid)?.userUuid ||
        members[0]?.userUuid;
      const previewFamilyDetails = {
        ...familyDetails,
        ...(currentMemberUuid && { [currentMemberUuid]: currentMemberDetails }),
      };
      const familyPayload = buildCreateFamilyPayload({
        membersList: members,
        tenantId,
        selectedHeadUuid: previewHeadUuid,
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
      <div className="family-preview-actions">
        {!isViewMode && (
          <button type="button" onClick={() => setShowAddMemberModal(true)} className="family-member-add-btn">
            <span className="family-member-add-btn-icon">+</span>
            <span>{t("ADD_ANOTHER_MEMBER_BTN")}</span>
          </button>
        )}
        <button type="button" onClick={handlePreview} disabled={loading} className="family-preview-print-button">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"
            strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <polyline points="6 9 6 2 18 2 18 9" />
            <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
            <rect x="6" y="14" width="12" height="8" />
          </svg>
          {t("FAMILY_PREVIEW_AND_DOWNLOAD_FORM")}
        </button>
      </div>
      {loading && <Loader />}
      {error && <p role="alert">{error}</p>}
      <section className="family-preview-section">
        <div className="create-profile-section-title">{t("FAMILY_MEMBER_ADDED_TITLE")}</div>
        {members.map((member, index) => {
          const memberFormData = detailsByMember[member.userUuid] || {};
          const profile = memberFormData.profileDetails || {};
          const memberName = member.name || profile.name || [profile.firstName, profile.lastName].filter(Boolean).join(" ");
          const isHeadOfFamily = member.isHead || selectedHeadUuid === member.userUuid;
          const relationship = isHeadOfFamily
            ? t("CORE_COMMON_HOF")
            : t(member.relationshipWithHead || profile.relationshipWithHof?.code || "-", {
                defaultValue: member.relationshipWithHead || profile.relationshipWithHof?.name || "-",
              });
          const title = (
            <>
              <span className="family-preview-member-number">{index + 1}</span>
              <span className="family-preview-member-name">
                {memberName || t("FAMILY_MEMBER_ADDED_TITLE")}
              </span>
              <span className={`family-preview-member-relation${isHeadOfFamily ? " is-hof" : ""}`}>
                {relationship}
              </span>
            </>
          );

          return (
            <div className="family-preview-member-row" key={member.userUuid || index}>
              <MemberDetailsAccordion
                title={title}
                onView={() => handleViewMember(member)}
                onEdit={() => handleEditMember(member)}
                onRemove={() => handleRemoveMember(member.userUuid)}
                canRemove={!isViewMode && members.length > 1 && member.userUuid !== loggedInUuid}
              >
                <FamilyMemberDetailsContent formData={memberFormData} />
              </MemberDetailsAccordion>
            </div>
          );
        })}
      </section>

      {!isViewMode && (
        <section className="family-preview-section">
          <div className="create-profile-section-title">
            {t("FAMILY_UPLOAD_SIGNED_SELF_ATTESTED_FORM")}
          </div>
          <FamilySelfAttested
            config={{ key: "selfAttested" }}
            formData={formData}
            onUpdate={onUpdate}
            embedded
          />
        </section>
      )}

      {!isViewMode && (
        <section className="family-preview-section">
          <div className="create-profile-section-title">{t("FAMILY_SUBMIT_FORM")}</div>
          <SubmitFamily config={{ texts: { submitBarLabel: "CREATE_FAMILY_ID_BTN" } }} formData={formData} embedded />
        </section>
      )}

      {showAddMemberModal && !isViewMode && (
        <AadhaarVerificationModal
          isOpen={showAddMemberModal}
          isModal
          mode="family"
          onClose={() => setShowAddMemberModal(false)}
          onSuccess={({ verifiedMember }) => {
            setShowAddMemberModal(false);
            navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?member=${verifiedMember?.userUuid}`, {
              state: { verifiedMember },
            });
          }}
        />
      )}
    </Card>
  );
};

/**
 * Renders a collapsed-by-default family-member row with member actions, an
 * expandable details area, and optional removal.
 *
 * @param {Object} props
 * @param {React.ReactNode} props.title - Member name and relationship shown in the row header.
 * @param {React.ReactNode} props.children - Member details displayed when expanded.
 * @param {Function} props.onView - Opens the member in read-only mode.
 * @param {Function} props.onEdit - Opens the member for editing.
 * @param {Function} props.onRemove - Removes the member from the staged family.
 * @param {boolean} props.canRemove - Whether the remove action is available.
 * @returns {React.ReactElement} Expandable member-details accordion.
 */
const MemberDetailsAccordion = ({
  title,
  children,
  onView,
  onEdit,
  onRemove,
  canRemove,
}) => {
  const { t } = useTranslation();
  const [expanded, setExpanded] = useState(false);

  return (
    <>
      <div className="family-preview-member-header">
        <div className="family-preview-member-header-left">
          <h3 className="family-preview-member-title">{title}</h3>
        </div>
        <div className="family-preview-member-actions">
          <button type="button" className="check-page-edit-btn" title={t("CORE_COMMON_VIEW")} aria-label={t("CORE_COMMON_VIEW")} onClick={onView}>
            <ViewsIcon />
          </button>
          <button type="button" className="check-page-edit-btn" title={t("CORE_COMMON_EDIT")} aria-label={t("CORE_COMMON_EDIT")} onClick={onEdit}>
            <EditIcon />
          </button>
          {canRemove && (
            <button type="button" className="check-page-edit-btn" title={t("REMOVE")} aria-label={t("REMOVE")} onClick={onRemove}>
              <DeleteIcon fill="#a82227" />
            </button>
          )}
          <button
            type="button"
            className="family-member-toggle"
            onClick={() => setExpanded((current) => !current)}
            aria-expanded={expanded}
            aria-label={expanded
              ? t("COMMON_COLLAPSE")
              : t("COMMON_EXPAND")}
          >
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
          </button>
        </div>
      </div>
      {expanded && <div className="check-page-section-body">{children}</div>}
    </>
  );
};

export default FamilyPreviewDetails;
