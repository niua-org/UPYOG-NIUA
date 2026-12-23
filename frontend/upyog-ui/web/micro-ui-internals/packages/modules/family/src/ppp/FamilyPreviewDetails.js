import React, { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, DeleteIcon, EditIcon, Loader, Row, StatusTable, SubmitBar, Toast, ViewsIcon } from "@nudmcdgnpm/digit-ui-react-components";
import { getFamilyHeadFields, getFamilyMembers, setFamilyMembers, useProfileUser } from "../utils";
import { buildCreateFamilyPayload, buildJoinFamilyPayload } from "../utils/payloads";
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
 * Unified family Preview page. Create Family reviews all staged members; Join Family
 * reviews the verified family and applicant. Both flows collect self-attested proof
 * before their corresponding final submission action.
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
  const buildProfileDetailsUrl = (memberId, mode) => {
    const params = new URLSearchParams(searchParams);
    if (isJoinFlow) params.set("flow", "join");
    else params.delete("flow");
    if (memberId) params.set("member", memberId);
    else params.delete("member");
    if (mode) params.set("mode", mode);
    else params.delete("mode");
    const query = params.toString();
    return `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails${query ? `?${query}` : ""}`;
  };
  const isViewMode = searchParams.get("mode") === "view";
  const [joinSession] = useState(() => {
    try {
      return JSON.parse(sessionStorage.getItem("Digit.family.joinData") || "null");
    } catch (sessionError) {
      console.error("Unable to read Join Family session data:", sessionError);
      return null;
    }
  });
  const isJoinFlow = searchParams.get("flow") === "join" || !!joinSession?.isJoinFlow;
  const verifiedData = joinSession?.verifiedData;
  const familyId = joinSession?.familyId || verifiedData?.familyId;
  const { user, loading: userLoading } = useProfileUser();
  const [previewUrl, setPreviewUrl] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [submittingJoin, setSubmittingJoin] = useState(false);
  const [joinToast, setJoinToast] = useState(null);
  const [showAddMemberModal, setShowAddMemberModal] = useState(false);

  const memberParam = searchParams.get("member");
  const loggedInUuid = Digit.UserService.getUser()?.info?.uuid;
  const currentMemberUuid = memberParam || loggedInUuid;
  const familyDetails = Digit.SessionStorage.get("Family_Details") || {};
  const [members, setMembers] = useState(() => {
    if (isJoinFlow) return [];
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
  const joinerParams = {
    ...(familyDetails[currentMemberUuid] || {}),
    ...formData,
  };
  const joinerRelationship = joinerParams.profileDetails?.relationshipWithHof;
  const joinerRelationshipCode = joinerRelationship?.code || joinerRelationship?.name || joinerRelationship;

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
    navigate(buildProfileDetailsUrl(isApplicant ? (isJoinFlow ? currentMemberUuid : null) : member.userUuid, "view"));
  };

  const handleEditMember = (member) => {
    const isApplicant = member.userUuid === loggedInUuid;
    navigate(buildProfileDetailsUrl(isApplicant ? (isJoinFlow ? currentMemberUuid : null) : member.userUuid));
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
      if (isJoinFlow) {
        const familyResponse = await Digit.FamilyService.familySearch(tenantId, { familyId });
        const family = familyResponse?.Families?.find((item) => item.familyId === familyId) || verifiedData?.family;
        if (!family) throw new Error(t("PROFILE_FAMILY_NOT_FOUND"));

        const joinPayload = buildJoinFamilyPayload({
          familyId,
          tenantId,
          applicantUserUuid: currentMemberUuid || loggedInUuid,
          verifiedData,
          applicantParams: joinerParams,
          relationshipCode: joinerRelationshipCode,
          user,
        });
        const existingMembers = family.members || [];
        const previewFamily = {
          ...family,
          familyId,
          tenantId,
          members: [
            ...existingMembers.filter((member) => member.userUuid !== joinPayload.member.userUuid),
            joinPayload.member,
          ],
        };
        const response = await Digit.PaymentService.generatePdf(
          tenantId,
          { Family: previewFamily },
          "family-preview"
        );
        const fileStoreId = response?.filestoreIds?.[0];
        if (!fileStoreId) {
          throw new Error(getPdfServiceErrorMessage(response) || t("FAMILY_PREVIEW_FAILED"));
        }

        const fileStoreUrls = await Digit.PaymentService.printReciept(tenantId, {
          fileStoreIds: fileStoreId,
        });
        const url = fileStoreUrls?.[fileStoreId];
        if (!url) throw new Error(t("FAILED_PREVIEW_URL_RETRIEVE"));
        setPreviewUrl(url);
        previewWindow.location.href = url;
        return;
      }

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

  const handleJoinFamily = async () => {
    const selfAttestedFileStoreId = formData?.selfAttested?.certificate?.fileStoreId;
    if (submittingJoin || !verifiedData || !selfAttestedFileStoreId) return;

    setSubmittingJoin(true);
    try {
      const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
      const applicantUserUuid = currentMemberUuid || loggedInUuid;
      const payload = buildJoinFamilyPayload({
        familyId,
        tenantId,
        applicantUserUuid,
        verifiedData,
        applicantParams: joinerParams,
        relationshipCode: joinerRelationshipCode,
        user,
        selfAttestedFileStoreId,
      });
      const response = await Digit.FamilyService.joinFamily(payload);
      if (response?.JoinRequest?.status !== "JOINED") throw new Error("JOIN_FAILED");

      sessionStorage.removeItem("Digit.family.joinData");
      sessionStorage.removeItem("Digit.family.resumeDraft");
      navigate(PROFILE_ROUTES.FAMILY_JOINED, {
        replace: true,
        state: {
          familyId,
          joinData: {
            familyId,
            tenantId,
            applicationDate: Date.now(),
            applicantUserUuid,
            status: response.JoinRequest.status,
          },
        },
      });
    } catch (joinError) {
      console.error("Unable to join family:", joinError);
      setJoinToast({
        error: true,
        label: joinError?.response?.data?.Errors?.[0]?.message || t("PROFILE_JOIN_FAMILY_FAILED"),
        id: Date.now(),
      });
      setSubmittingJoin(false);
    }
  };

  if (isJoinFlow) {
    const applicantUserUuid = currentMemberUuid || loggedInUuid;
    const applicantName = joinerParams.profileDetails?.name ||
      [joinerParams.profileDetails?.firstName, joinerParams.profileDetails?.lastName].filter(Boolean).join(" ");
    const applicantRelationship = joinerRelationshipCode
      ? t(joinerRelationshipCode, { defaultValue: joinerRelationship?.name || joinerRelationshipCode })
      : t("PROFILE_APPLICANT_DETAILS");

    return (
      <>
        <Card>
          <div className="family-preview-actions">
            <button type="button" onClick={handlePreview} disabled={loading || userLoading || !verifiedData} className="family-preview-print-button">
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
            <div className="create-profile-section-title">{t("PROFILE_FOUND_FAMILY")}</div>
            <div className="family-preview-member-row">
              <MemberDetailsAccordion
                title={
                  <>
                    <span className="family-preview-member-number">1</span>
                    <span className="family-preview-member-name">{t("PROFILE_FOUND_FAMILY")}</span>
                    <span className="family-preview-member-relation is-hof">{t("CORE_COMMON_HOF")}</span>
                  </>
                }
                onView={() => {}}
                onEdit={() => {}}
                showActions={false}
                defaultExpanded
              >
                {verifiedData ? (
                  <StatusTable>
                    {getFamilyHeadFields(verifiedData, t).map(([key, value], index) => (
                      <Row key={`${key}-${index}`} label={t(key)} text={value || t("PROFILE_NOT_APPLICABLE")} />
                    ))}
                  </StatusTable>
                ) : (
                  <div className="profile-message">{t("PROFILE_FAMILY_NOT_FOUND")}</div>
                )}
              </MemberDetailsAccordion>
            </div>
          </section>

          <section className="family-preview-section">
            <div className="create-profile-section-title">{t("PROFILE_APPLICANT_DETAILS")}</div>
            <div className="family-preview-member-row">
              <MemberDetailsAccordion
                title={
                  <>
                    <span className="family-preview-member-number">2</span>
                    <span className="family-preview-member-name">{applicantName || t("PROFILE_APPLICANT_DETAILS")}</span>
                    <span className="family-preview-member-relation">{applicantRelationship}</span>
                  </>
                }
                onView={() => navigate(buildProfileDetailsUrl(currentMemberUuid, "view"))}
                onEdit={() => navigate(buildProfileDetailsUrl(currentMemberUuid))}
                defaultExpanded
              >
                {userLoading ? <Loader /> : <FamilyMemberDetailsContent formData={joinerParams} />}
              </MemberDetailsAccordion>
            </div>
          </section>
        </Card>

        {!isViewMode && (
          <Card>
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
            <section className="family-preview-section">
              <SubmitBar
                label={t("PROFILE_JOIN_FAMILY")}
                onSubmit={handleJoinFamily}
                disabled={
                  submittingJoin ||
                  userLoading ||
                  !verifiedData ||
                  !applicantUserUuid ||
                  !formData?.selfAttested?.certificate?.fileStoreId
                }
              />
            </section>
          </Card>
        )}
        {submittingJoin && <Loader />}
        {joinToast && (
          <Toast
            key={joinToast.id}
            error={joinToast.error}
            label={joinToast.label}
            duration={5000}
            onClose={() => setJoinToast(null)}
          />
        )}
      </>
    );
  }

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
            navigate(buildProfileDetailsUrl(verifiedMember?.userUuid), {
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
  showActions = true,
  defaultExpanded = false,
}) => {
  const { t } = useTranslation();
  const [expanded, setExpanded] = useState(defaultExpanded);

  return (
    <>
      <div className="family-preview-member-header">
        <div className="family-preview-member-header-left">
          <h3 className="family-preview-member-title">{title}</h3>
        </div>
        <div className="family-preview-member-actions">
          {showActions && (
            <>
              <button type="button" className="check-page-edit-btn" title={t("CORE_COMMON_VIEW")} aria-label={t("CORE_COMMON_VIEW")} onClick={onView}>
                <ViewsIcon />
              </button>
              <button type="button" className="check-page-edit-btn" title={t("CORE_COMMON_EDIT")} aria-label={t("CORE_COMMON_EDIT")} onClick={onEdit}>
                <EditIcon />
              </button>
            </>
          )}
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
