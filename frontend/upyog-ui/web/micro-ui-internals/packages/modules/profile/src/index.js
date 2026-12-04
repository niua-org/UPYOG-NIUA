import { AppContainer, BackButton, PrivateRoute } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { Route, Routes, useLocation } from "react-router-dom";
import { useTranslation } from "react-i18next";
import ProfileBreadCrumb from "./components/ProfileBreadCrumb";
import ApplicationDetails from "./pages/employee/ApplicationDetails";

const App = () => {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const searchParams = new URLSearchParams(location.search);
  const flow = searchParams.get("flow");

  const ProfileDetails = Digit?.ComponentRegistryService?.getComponent("ProfileDetails");
  const EditProfile = Digit?.ComponentRegistryService?.getComponent("EditProfile");
  const JoinExistingFamily = Digit?.ComponentRegistryService?.getComponent("JoinExistingFamily");
  const FamilyJoinedResponse = Digit?.ComponentRegistryService?.getComponent("FamilyJoinedResponse");
  const FoundFamily = Digit?.ComponentRegistryService?.getComponent("FoundFamily");
  const VerifyProfile = Digit?.ComponentRegistryService?.getComponent("VerifyProfile");
  const AddFamilyMember = Digit?.ComponentRegistryService?.getComponent("AddFamilyMember");
  const FamilyMemberVerified = Digit?.ComponentRegistryService?.getComponent("FamilyMemberVerified");
  const FamilyMemberAdded = Digit?.ComponentRegistryService?.getComponent("FamilyMemberAdded");
  const FamilyCreatedResponse = Digit?.ComponentRegistryService?.getComponent("FamilyCreatedResponse");
  const FamilyDashboard = Digit?.ComponentRegistryService?.getComponent("FamilyDashboard");
  const FamilyCreate = Digit?.ComponentRegistryService?.getComponent("FamilyCreate");

  // Response screens check
  const isResponsePage =
    location.pathname.includes("family-joined") ||
    location.pathname.includes("family-created") ||
    location.pathname.includes("family-join-acknowledgement") ||
    location.pathname.includes("family-create-acknowledgement");

  // Determine active flow
  const isJoinFlow =
    location.pathname.includes("join-family") ||
    location.pathname.includes("found-family") ||
    flow === "join";

  const isCreateFlow =
    (location.pathname.includes("create-family") && flow !== "join") ||
    location.pathname.includes("family-member-added") ||
    location.pathname.includes("add-family-member") ||
    location.pathname.includes("family-member-verified");

  // Breadcrumbs only render during Create Family and Join Family flows, never on Response or Dashboard screens
  const shouldShowBreadCrumb = !isResponsePage && (isJoinFlow || isCreateFlow);

  return (
    <span className="profile-citizen">
      <AppContainer>
        <BackButton onClick={isResponsePage ? () => navigate("/upyog-ui/citizen") : undefined}>
          {t("CS_COMMON_BACK")}
        </BackButton>
        {shouldShowBreadCrumb && <ProfileBreadCrumb />}
        <Routes>
          <Route path="profile-details" element={<PrivateRoute><ProfileDetails /></PrivateRoute>} />
          <Route path="edit-details" element={<PrivateRoute><EditProfile /></PrivateRoute>} />
          <Route path="join-family" element={<PrivateRoute><JoinExistingFamily /></PrivateRoute>} />
          <Route path="family-joined" element={<PrivateRoute><FamilyJoinedResponse /></PrivateRoute>} />
          <Route path="family-join-acknowledgement" element={<PrivateRoute><FamilyJoinedResponse /></PrivateRoute>} />
          <Route path="found-family" element={<PrivateRoute><FoundFamily /></PrivateRoute>} />
          <Route path="verify-profile" element={<PrivateRoute><VerifyProfile /></PrivateRoute>} />
          <Route path="add-family-member" element={<PrivateRoute><AddFamilyMember /></PrivateRoute>} />
          <Route path="family-member-verified" element={<PrivateRoute><FamilyMemberVerified /></PrivateRoute>} />
          <Route path="family-member-added" element={<PrivateRoute><FamilyMemberAdded /></PrivateRoute>} />
          <Route path="family-created" element={<PrivateRoute><FamilyCreatedResponse /></PrivateRoute>} />
          <Route path="family-create-acknowledgement" element={<PrivateRoute><FamilyCreatedResponse /></PrivateRoute>} />
          <Route path="family-dashboard" element={<PrivateRoute><FamilyDashboard /></PrivateRoute>} />
          <Route path="create-family/*" element={<PrivateRoute><FamilyCreate /></PrivateRoute>} />
          <Route path="family-summary/:id" element={<PrivateRoute><ApplicationDetails isCitizenView /></PrivateRoute>} />
        </Routes>
      </AppContainer>
    </span>
  );
};

export default App;