import React, { useState, useEffect, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  Card,
  CardHeader,
  CardLabel,
  SubmitBar,
  Toast,
  Loader,
  Table,
  DeleteIcon,
  EditIcon,
  ViewsIcon,
} from "@nudmcdgnpm/digit-ui-react-components";

import { getFamilyMembers, setFamilyMembers } from "../utils";
import { PROFILE_ROUTES } from "../utils/constants";
import AadhaarVerificationModal from "../verifications/AadhaarVerificationModal";

/**
 * Retrieves the applicant's relationship with the head of family from the
 * CreateProfile step data stored in session storage.
 *
 * @param {string} uuid - Applicant's user UUID.
 * @returns {string} Uppercase relationship code or name, or an empty string when unavailable.
 */
const getApplicantRelationship = (uuid) => {
  try {
    const familyDetails = Digit.SessionStorage.get("Family_Details") || {};
    const rel = familyDetails[uuid]?.profileDetails?.relationshipWithHof;
    if (!rel) return "";
    return String(rel?.code || rel?.name || (typeof rel === "string" ? rel : "")).toUpperCase();
  } catch {
    return "";
  }
};

/**
 * Creates the initial family member record for the logged-in applicant.
 *
 * @param {Object} currentUser - User profile from `Digit.UserService.getUser()?.info`.
 * @param {string} [relationshipWithHead=""] - Relationship selected in CreateProfile (for example, `SELF`).
 * @returns {Object} Applicant member data, including identity, contact, and initial head-of-family status.
 */
const createInitialApplicant = (currentUser, relationshipWithHead = "") => ({
  userUuid: currentUser?.uuid,
  name: currentUser?.name || "",
  relationshipWithHead: relationshipWithHead || "",
  isHead: true,
  isApplicant: true,
  mobileNumber: currentUser?.mobileNumber,
  gender: currentUser?.gender,
  aadhaarLast4: currentUser?.aadhaarNumber ? String(currentUser.aadhaarNumber).slice(-4) : undefined,
});

/**
 * FamilyMemberAdded Component
 *
 * Renders the Create Family wizard step for reviewing family members and choosing
 * the head of family. The applicant is seeded from the logged-in user's profile;
 * saved family members are restored when they belong to that applicant.
 *
 * The table shows each member's name and relationship, allows one member to be
 * selected as head of family, and provides view/edit actions. Members other than
 * the applicant can be removed. Additional members are added through the Aadhaar
 * verification modal. Continuing requires a selected head and a relationship for
 * every other member; the selection is saved before advancing to the next wizard
 * step or the family preview.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration; its `key` is used when advancing with `onSelect`.
 * @param {Function} [props.onSelect] - Advances the wizard when provided alongside `config.key`.
 * @returns {React.ReactElement} Family member review and head-of-family selection step.
 */
const FamilyMemberAdded = ({ config, onSelect }) => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const [searchParams] = useSearchParams();
  const loggedInUuid = Digit.UserService.getUser()?.info?.uuid;

  // Initialize family members list: Read from sessionStorage or seed with logged-in user
  const [members, setMembers] = useState(() => {
    const stored = getFamilyMembers();
    const applicantRel = getApplicantRelationship(loggedInUuid);

    // Validate stored members belong to currently logged-in user to prevent stale/cross-user data
    if (stored && stored.length > 0 && stored.some((m) => m.userUuid === loggedInUuid)) {
      const updated = stored.map((m) => {
        if (m.userUuid === loggedInUuid) {
          return {
            ...m,
            relationshipWithHead: applicantRel || m.relationshipWithHead || "SELF",
          };
        }
        return m;
      });
      setFamilyMembers(updated);
      return updated;
    }
    const currentUser = Digit.UserService.getUser()?.info;
    if (currentUser?.uuid) {
      const initialHead = createInitialApplicant(currentUser, applicantRel);
      setFamilyMembers([initialHead]);
      return [initialHead];
    }
    return [];
  });

  const [toast, setToast] = useState(null);
  const [showAddMemberModal, setShowAddMemberModal] = useState(false);

  // Track the userUuid of the member currently designated as Head of Family via radio button
  const [selectedHeadUuid, setSelectedHeadUuid] = useState(() => {
    const existingHead = members.find((m) => m.isHead);
    return existingHead?.userUuid || members[0]?.userUuid || loggedInUuid || "";
  });

  // Ensure applicant is seeded on mount; if unauthenticated, redirect to profile details
  useEffect(() => {
    const currentUser = Digit.UserService.getUser()?.info;
    const applicantRel = getApplicantRelationship(loggedInUuid || currentUser?.uuid);

    if (!members.length) {
      if (currentUser?.uuid) {
        const initialHead = createInitialApplicant(currentUser, applicantRel);
        setFamilyMembers([initialHead]);
        setMembers([initialHead]);
        setSelectedHeadUuid(initialHead.userUuid);
      } else {
        navigate(PROFILE_ROUTES.DETAILS, { replace: true });
      }
    } else if (applicantRel) {
      setMembers((prev) => {
        const applicant = prev.find((m) => m.userUuid === loggedInUuid);
        if (applicant && (!applicant.relationshipWithHead || applicant.relationshipWithHead !== applicantRel)) {
          const updated = prev.map((m) => (m.userUuid === loggedInUuid ? { ...m, relationshipWithHead: applicantRel } : m));
          setFamilyMembers(updated);
          return updated;
        }
        return prev;
      });
    }
  }, [members.length, navigate, loggedInUuid]);

  /**
   * Remove a family member from the table.
   * If the removed member was currently selected as Head, default Head back to applicant.
   */
  const handleRemoveMember = (userUuidToRemove) => {
    setMembers((prev) => {
      const updated = prev.filter((m) => m.userUuid !== userUuidToRemove);
      setFamilyMembers(updated);
      if (selectedHeadUuid === userUuidToRemove) {
        setSelectedHeadUuid(loggedInUuid || updated[0]?.userUuid || "");
      }
      return updated;
    });
  };

  const getProfileDetailsUrl = (memberId, mode) => {
    const params = new URLSearchParams(searchParams);
    if (memberId) params.set("member", memberId);
    else params.delete("member");
    if (mode) params.set("mode", mode);
    else params.delete("mode");
    const query = params.toString();
    return `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails${query ? `?${query}` : ""}`;
  };

  // View opens the Create Family steps in read-only view mode for that member
  const handleViewMember = (member, isApplicant) =>
    navigate(getProfileDetailsUrl(isApplicant ? null : member.userUuid, "view"));

  // Edit re-opens the Create Family steps for that member; their saved details are prefilled from the flow data
  const handleEditMember = (member, isApplicant) =>
    navigate(getProfileDetailsUrl(isApplicant ? null : member.userUuid));

  // Table column specifications conforming to Digit UI <Table>
  const columns = useMemo(() => [
    {
      Header: t("CORE_COMMON_NAME"),
      accessor: "name",
      Cell: ({ row }) => {
        const member = row.original;
        const isApplicant = member.userUuid === loggedInUuid;
        return (
          <div className="family-member-name-wrap">
            <span className="family-member-name-text">
              {member.name}
            </span>
            {isApplicant && (
              <span className="family-member-you-badge">
                {t("CORE_COMMON_YOU")}
              </span>
            )}
          </div>
        );
      },
    },
    {
      Header: t("PROFILE_RELATIONSHIP_WITH_HOF"),
      accessor: "relationshipWithHead",
      Cell: ({ row }) => (
        <span className="family-member-relationship-text">
          {t(row.original.relationshipWithHead) || "-"}
        </span>
      ),
    },
    {
      Header: t("HEAD_OF_FAMILY_COL"),
      accessor: "isHead",
      Cell: ({ row }) => {
        const member = row.original;
        const isSelected = selectedHeadUuid === member.userUuid;
        return (
          <div
            className="family-member-radio-wrap"
            onClick={() => setSelectedHeadUuid(member.userUuid)}
          >
            <input
              type="radio"
              name="hof_selection"
              checked={isSelected}
              onChange={() => setSelectedHeadUuid(member.userUuid)}
              className="family-member-radio-input"
            />
          </div>
        );
      },
    },
    {
      Header: t("ACTIONS"),
      accessor: "actions",
      Cell: ({ row }) => {
        const member = row.original;
        const isApplicant = member.userUuid === loggedInUuid;

        return (
          <div className="family-member-actions-wrap">
            <button type="button" className="family-member-delete-btn" title={t("CORE_COMMON_VIEW")} onClick={() => handleViewMember(member, isApplicant)}>
              <ViewsIcon />
            </button>
            {/* Applicant edits the profile steps; added members only have their relationship editable */}
            <button type="button" className="family-member-delete-btn" title={t("CORE_COMMON_EDIT")} onClick={() => handleEditMember(member, isApplicant)}>
              <EditIcon />
            </button>
            {/* If there is only one row, the Delete button should not be displayed */}
            {members.length > 1 && (
              <button type="button" className="family-member-delete-btn" title={t("REMOVE")} disabled={isApplicant} onClick={() => handleRemoveMember(member.userUuid)}>
                <DeleteIcon fill={isApplicant ? "#9CA3AF" : "#a82227"} className="family-member-delete-icon" />
              </button>
            )}
          </div>
        );
      },
    },
  ], [members, selectedHeadUuid, loggedInUuid, t]);

  // Open Aadhaar verification modal to add another family member
  const handleAddAnother = () => {
    setShowAddMemberModal(true);
  };

  const handleNext = () => {
    if (!selectedHeadUuid) return;
    const unassignedMember = members.find((m) => m.userUuid !== selectedHeadUuid && !m.relationshipWithHead);
    if (unassignedMember) {
      setToast({ type: "error", message: t("ERR_SELECT_RELATIONSHIP_FOR_ALL"), id: Date.now() });
      return;
    }

    setFamilyMembers(members.map((member) => ({
      ...member,
      isHead: member.userUuid === selectedHeadUuid,
    })));
    if (onSelect && config?.key) {
      onSelect(config.key, {});
      return;
    }
    const query = searchParams.toString();
    navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/previewDetails${query ? `?${query}` : ""}`);
  };

  if (!members.length) return <Loader />;

  return (
    <React.Fragment>
      <Card>
        {/* Card Header & Section Subtitle */}
        <CardHeader>{t("FAMILY_MEMBER_ADDED_TITLE")}</CardHeader>
        <CardLabel className="family-member-head-label">
          {t("SELECT_HEAD_OF_FAMILY")}
        </CardLabel>

        {/* Member Table */}
        <div className="family-member-table-wrapper">
          <Table
            t={t}
            data={members}
            columns={columns}
            isPaginationRequired={false}
            totalRecords={members.length}
            getCellProps={() => ({
              className: "family-member-table-cell",
            })}
          />
        </div>

        {/* Add Another Member Action Button */}
        <div className="family-member-add-another-section">
          <button
            type="button"
            onClick={handleAddAnother}
            className="family-member-add-btn"
          >
            <span className="family-member-add-btn-icon">+</span>
            <span>{t("ADD_ANOTHER_MEMBER_BTN")}</span>
          </button>
        </div>

        <SubmitBar label={t("COMMON_SAVE_NEXT")} onSubmit={handleNext} disabled={!selectedHeadUuid} />
      </Card>

      {/* Toast Notification Container */}
      {toast && (
        <div className="profile-toast-container">
          <Toast key={toast.id} error={toast.type === "error"} label={toast.message} duration={4000} onClose={() => setToast(null)} />
        </div>
      )}

      {/* Aadhaar Verification Modal to add family member */}
      {showAddMemberModal && (
        <AadhaarVerificationModal
          isOpen={showAddMemberModal}
          isModal={true}
          mode="family"
          onClose={() => setShowAddMemberModal(false)}
          onSuccess={({ verifiedMember }) => {
            setShowAddMemberModal(false);
            // Pass verifiedMember in router state so mobile is prefilled & locked without storing PII in sessionStorage
            navigate(getProfileDetailsUrl(verifiedMember?.userUuid), {
              state: { verifiedMember },
            });
          }}
        />
      )}
    </React.Fragment>
  );
};

export default FamilyMemberAdded;
