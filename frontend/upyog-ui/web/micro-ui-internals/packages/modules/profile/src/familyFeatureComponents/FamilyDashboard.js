import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Card, Loader, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { PROFILE_ROUTES } from "../utils/constants";
// import AadhaarVerificationModal from "../verifications/AadhaarVerificationModal"; // Add member wapas lana ho to uncomment

/**
 * Family dashboard screen.
 * Loads the logged-in user's family details using the family dashboard API
 * and displays the family members and their relationships.
 * Routed from the MDMS route `PROFILE_FAMILY_DASHBOARD`.
 */

const FamilyDashboard = () => {
  const { t } = useTranslation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const stateId = Digit.ULBService.getStateId();
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [toast, setToast] = useState(null);
  const [photoMap, setPhotoMap] = useState({});
  const loggedInUserUuid = Digit.UserService.getUser()?.info?.uuid;

  // const [showAddMemberModal, setShowAddMemberModal] = useState(false);

  useEffect(() => {
    const fetchFamilyDashboard = async () => {
      try {
        setLoading(true);
        const uuid = Digit.UserService.getUser()?.info?.uuid;

        if (!uuid) {
          throw new Error("USER_NOT_FOUND");
        }
        const userResponse = await Digit.FamilyService.familySearch(tenantId, { memberUserUuid:uuid });

        const user = userResponse?.Families?.[0];
        const familyId = user?.familyId;

        if (!familyId) {
          throw new Error("FAMILY_ID_NOT_FOUND");
        }
        const data = await Digit.FamilyService.familyDashboard(tenantId, familyId);
        setDashboard(data?.dashboard);
      } catch (error) {
        setToast({
          error: true,
          label: error.message === "FAMILY_ID_NOT_FOUND" ? "FAMILY_ID_NOT_FOUND" : "FAMILY_ID_NOT_FOUND_FETCH_DETAILS",
          id: Date.now()
        });
      } finally {
        setLoading(false);
      }
    };

    fetchFamilyDashboard();
  }, [tenantId]);

  // Fetch photos for all members who have a photo fileStoreId
  useEffect(() => {
    if (!dashboard?.activeMembers?.length) return;

    const fetchPhotos = async () => {
      const members = dashboard.activeMembers;
      const map = {};
      await Promise.all(
        members.map(async (member) => {
          const photoId = member.photo || member.citizenDetails?.photo;
          if (!photoId) return;
          try {
            const res = await Digit.UploadServices.Filefetch([photoId], stateId);
            const url = res?.data?.fileStoreIds?.[0]?.url;
            if (url) map[member.userUuid] = url.split(",")[0];
          } catch {
            // photo fetch fail — fallback to initials
          }
        })
      );
      setPhotoMap(map);
    };

    fetchPhotos();
  }, [dashboard, stateId]);

  // const handleAddNewMember = () => setShowAddMemberModal(true);

  // convert DOB from milliseconds to DD/MM/YYYY format
  const formatDOB = (dob) => {
  if (!dob) return "";

  const date = new Date(Number(dob));

  if (isNaN(date.getTime())) return "";

  const day = String(date.getDate()).padStart(2, "0");
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const year = date.getFullYear();

  return `${day}/${month}/${year}`;
};

  const getInitials = (name) => {
    if (!name) return "";
    const words = name.trim().split(/\s+/);
    if (words.length === 1) return words[0].substring(0, 2).toUpperCase();
    return `${words[0][0]}${words[words.length - 1][0]}`.toUpperCase();
  };

  if (loading) {
    return <Card className="family-dashboard-page-card"><Loader /></Card>;
  }

  if (!dashboard) {
    return (
      <Card className="family-dashboard-page-card">
        <div className="family-dashboard-page-title">{t("PROFILE_MY_FAMILY")}</div>
        <div className="family-dashboard-summary">{t("PROFILE_FAMILY_LOAD_ERROR")}</div>
        {toast && <Toast key={toast.id} error={toast.error} label={toast.label} duration={3000} onClose={() => setToast(null)} />}
      </Card>
    );
  }

  const members = dashboard.activeMembers || [];
  const headOfFamily = members.find((member) => member.isHead === true);

  return (
    <React.Fragment>
      <Card className="family-dashboard-page-card">
        <div className="family-dashboard-header-row">
          <div className="family-dashboard-page-title">{t("PROFILE_MY_FAMILY")}</div>
          <div style={{ display: "flex", alignItems: "center", gap: "12px" }}>
            <div className="family-dashboard-family-id-badge">{dashboard.familyId}</div>
            {dashboard.familyId && (
              <button
                type="button"
                className="profile-tab profile-tab-active"
                onClick={() => navigate(`${PROFILE_ROUTES.FAMILY_SUMMARY}/${dashboard.familyId}`)}
              >
                {t("PROFILE_SEE_ALL_DETAILS")}
              </button>
            )}
          </div>
        </div>

        <div className="family-dashboard-summary">
          <div className="family-dashboard-summary-line">
            <span className="family-dashboard-summary-label">{t("PROFILE_HEAD_OF_FAMILY")}:</span>
            <span className="family-dashboard-summary-value">{headOfFamily?.name || dashboard.headName}</span>
          </div>
          <div className="family-dashboard-summary-line">
            <span className="family-dashboard-summary-label">{t("PROFILE_TOTAL_REGISTERED_MEMBERS")}:</span>
            <span className="family-dashboard-summary-value">{dashboard.totalMembersCount}</span>
          </div>
        </div>

        <div className="family-dashboard-members-header">
          <div className="family-dashboard-members-title">{t("PROFILE_REGISTERED_MEMBERS")}</div>
          {/* Add member link wapas lana ho to:
          <button type="button" className="family-dashboard-add-member-link" onClick={handleAddNewMember}>
            <span className="family-dashboard-add-member-plus">+</span>
            {t("PROFILE_ADD_MEMBER")}
          </button> */}
        </div>

        <div className="family-dashboard-members-grid">
          {members.map((member) => {
            const citizenDetails = member.citizenDetails || {};
            const name = member.name || citizenDetails.name || "";
            const relationship = citizenDetails.relationshipWithHead || "";
            const isCurrentUser = member.userUuid === loggedInUserUuid;
            const isHead = member.isHead === true;
            const isVerified = member.isVerified === true;
            const photoUrl = photoMap[member.userUuid];
            const mobile = citizenDetails.mobileNumber;
            const email = citizenDetails.emailId;
            const gender = citizenDetails.gender;
            const dob = citizenDetails.dob ? formatDOB(citizenDetails.dob) : "";
            const hasDetails = mobile || email || gender || dob;

            return (
              <div
                key={member.id}
                className={`family-dashboard-member-card${isHead ? " family-dashboard-member-card-hof" : ""}`}
              >
                <div className="family-dashboard-member-top">
                  <div className="family-dashboard-avatar">
                    {photoUrl ? (
                      <img src={photoUrl} alt={name} className="family-dashboard-avatar-img" />
                    ) : (
                      getInitials(name)
                    )}
                  </div>

                  <div className="family-dashboard-member-info">
                    <div className="family-dashboard-member-name">
                      <span>{name}</span>
                      {isHead && <span className="profile-hof-badge">{t("CORE_COMMON_HOF", "HOF")}</span>}
                    </div>

                    <div className="family-dashboard-member-relationship">
                      <span className="family-dashboard-bullet">•</span>
                      <span>
                        {t(relationship)}
                        {isCurrentUser && <span className="family-dashboard-you-text"> {t("CORE_COMMON_YOU")}</span>}
                      </span>
                    </div>

                    {isVerified && <div className="family-dashboard-verified-badge">{t("PROFILE_VERIFIED")}</div>}
                  </div>
                </div>

                {hasDetails && (
                  <div className="family-dashboard-member-details">
                    {mobile && (
                      <div className="family-dashboard-member-detail-row">
                        <span className="family-dashboard-detail-label">{t("CORE_COMMON_PROFILE_MOBILE_NUMBER")}:</span>
                        <span className="family-dashboard-detail-value">{mobile}</span>
                      </div>
                    )}
                    {email && (
                      <div className="family-dashboard-member-detail-row">
                        <span className="family-dashboard-detail-label">{t("CORE_COMMON_PROFILE_EMAIL")}:</span>
                        <span className="family-dashboard-detail-value">{email}</span>
                      </div>
                    )}
                    {gender && (
                      <div className="family-dashboard-member-detail-row">
                        <span className="family-dashboard-detail-label">{t("CORE_COMMON_PROFILE_GENDER")}:</span>
                        <span className="family-dashboard-detail-value">{t(gender)}</span>
                      </div>
                    )}
                    {dob && (
                      <div className="family-dashboard-member-detail-row">
                        <span className="family-dashboard-detail-label">{t("CORE_COMMON_PROFILE_DOB")}:</span>
                        <span className="family-dashboard-detail-value">{dob}</span>
                      </div>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </Card>

      {toast && <Toast key={toast.id} error={toast.error} label={toast.label} duration={3000} onClose={() => setToast(null)} />}

      {/* Add member modal wapas lana ho to uncomment (import + state + handler bhi):
      {showAddMemberModal && (
        <AadhaarVerificationModal
          isOpen={showAddMemberModal}
          isModal={true}
          mode="family"
          onClose={() => setShowAddMemberModal(false)}
          onSuccess={({ verifiedMember }) => {
            setShowAddMemberModal(false);
            navigate(`${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails?member=${verifiedMember?.userUuid}`, {
              state: { verifiedMember },
            });
          }}
        />
      )} */}
    </React.Fragment>
  );
};

export default FamilyDashboard;