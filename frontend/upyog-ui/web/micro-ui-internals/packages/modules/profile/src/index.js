import React from "react";
import { AppContainer, BackButton, PrivateRoute } from "@nudmcdgnpm/digit-ui-react-components";
import { Route, Routes } from "react-router-dom";
import { useTranslation } from "react-i18next";

const App = () => {
  const { t } = useTranslation();

  const ProfileDetails = Digit?.ComponentRegistryService?.getComponent("ProfileDetails");
  const EditProfile = Digit?.ComponentRegistryService?.getComponent("EditProfile");


  return (
    <span className="profile-citizen">
      <AppContainer>
        <BackButton>
          {t("CS_COMMON_BACK")}
        </BackButton>
        <Routes>
          <Route path="profile-details" element={<PrivateRoute><ProfileDetails /></PrivateRoute>} />
          <Route path="edit-details" element={<PrivateRoute><EditProfile /></PrivateRoute>} />
        </Routes>
      </AppContainer>
    </span>
  );
};

export default App;