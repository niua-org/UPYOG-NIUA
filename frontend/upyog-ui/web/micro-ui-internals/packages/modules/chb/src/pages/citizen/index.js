import { AppContainer, BackButton, PrivateRoute } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { Outlet, Route, Routes } from "react-router-dom";
import { shouldHideBackButton } from "../../utils";

const hideBackButtonConfig = [{ screenPath: "editbookHall/acknowledgement" }];

function CitizenCHBLayout() {
  return (
    <span className="chb-citizen chb-index-fullwidth">
      <AppContainer>
        {!shouldHideBackButton(hideBackButtonConfig) && <BackButton />}
        <Outlet />
      </AppContainer>
    </span>
  );
}

export default function CitizenCHB() {
  const registry = Digit.ComponentRegistryService;
  const CHBCreate = registry.getComponent("CHBCreate");
  const CHBApplicationDetails = registry.getComponent("CHBApplicationDetails");
  const CHBMyApplications = registry.getComponent("CHBMyApplications");
  const CHBMapView = registry.getComponent("CHBMapView");

  return (
    <Routes>
      {/* The booking wizard supplies its own shared Back button and content layout. */}
      <Route path="bookHall/*" element={<PrivateRoute><CHBCreate /></PrivateRoute>} />
      <Route element={<CitizenCHBLayout />}>
        <Route path="myBookings/*" element={<PrivateRoute><CHBMyApplications /></PrivateRoute>} />
        <Route path="application/:acknowledgementIds/:tenantId" element={<PrivateRoute><CHBApplicationDetails /></PrivateRoute>} />
        <Route path="map/*" element={<PrivateRoute><CHBMapView /></PrivateRoute>} />
      </Route>
    </Routes>
  );
}
