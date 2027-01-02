import { AppContainer, BackButton, PrivateRoute } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { Outlet, Route, Routes } from "react-router-dom";
import { shouldHideBackButton } from "../../utils";

const hideBackButtonConfig = [];

/**
 * Shared citizen layout shell for non-wizard ADS routes (My Bookings and Application Details).
 *
 * @returns {React.ReactElement} Citizen layout wrapper.
 */
function CitizenADSLayout() {
  return (
    <span className="ads-citizen ads-index-fullwidth">
      <AppContainer>
        {!shouldHideBackButton(hideBackButtonConfig) && <BackButton>Back</BackButton>}
        <Outlet />
      </AppContainer>
    </span>
  );
}

const App = () => {
  const ADSCreate = Digit?.ComponentRegistryService?.getComponent("ADSCreate");
  const ADSMyApplications = Digit?.ComponentRegistryService?.getComponent("ADSMyApplications");
  const ADSApplicationDetails = Digit?.ComponentRegistryService?.getComponent("ADSApplicationDetails");

  return (
    <Routes>
      {/* The booking wizard supplies its own shared Back button and responsive layout. */}
      <Route path="bookad/*" element={<PrivateRoute><ADSCreate /></PrivateRoute>} />
      <Route element={<CitizenADSLayout />}>
        <Route path="myBookings/*" element={<PrivateRoute><ADSMyApplications /></PrivateRoute>} />
        <Route path="application/:acknowledgementIds/:tenantId" element={<PrivateRoute><ADSApplicationDetails /></PrivateRoute>} />
      </Route>
    </Routes>
  );
};
export default App;
