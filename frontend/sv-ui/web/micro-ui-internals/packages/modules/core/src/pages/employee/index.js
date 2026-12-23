import React, { useEffect, Fragment } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { AppModules } from "../../components/AppModules";
import ErrorBoundary from "../../components/ErrorBoundaries";
import TopBarSideBar from "../../components/TopBarSideBar";
import ChangePassword from "./ChangePassword";
import ForgotPassword from "./ForgotPassword";
import LanguageSelection from "./LanguageSelection";
import EmployeeLogin from "./Login";
import UserProfile from "../citizen/Home/UserProfile";
import ErrorComponent from "../../components/ErrorComponent";
import { PrivateRoute } from "@nudmcdgnpm/digit-ui-react-components";

const userScreensExempted = ["user/profile", "user/error"];

/**
 * Renders the employee shell, account routes, and service modules.
 *
 * @param {Object} props Employee application settings.
 * @param {Object} props.stateInfo State branding and configuration.
 * @param {Object} props.userDetails Current employee details.
 * @param {boolean} props.CITIZEN Citizen portal flag passed to the top bar.
 * @param {Object} props.cityDetails Current city information.
 * @param {boolean} props.mobileView Whether to use the mobile shell.
 * @param {Function} props.handleUserDropdownSelection Handles top-bar account actions.
 * @param {string} props.logoUrl URL of the portal logo.
 * @param {boolean} [props.DSO] Whether to center the main content.
 * @param {string} props.stateCode State tenant code.
 * @param {Array} props.modules Service modules available in the employee portal.
 * @param {Array} props.appTenants Tenant records passed to the service modules.
 * @param {string} [props.sourceUrl] Asset source URL.
 * @param {string} [props.pathname] Caller-supplied route path.
 * @param {Object} props.initData Initialization data used by the error views.
 * @returns {React.ReactElement} Employee portal shell and routes.
 */
const EmployeeApp = ({
  stateInfo,
  userDetails,
  CITIZEN,
  cityDetails,
  mobileView,
  handleUserDropdownSelection,
  logoUrl,
  DSO,
  stateCode,
  modules,
  appTenants,
  sourceUrl,
  pathname,
  initData,
}) => {

  const navigate = Digit.Hooks.useCustomNavigate();

  const { t } = useTranslation();

  const location = useLocation();
  const showLanguageChange = location?.pathname?.includes("language-selection");
  const isUserProfile = userScreensExempted.some((url) => location?.pathname?.includes(url));

  useEffect(() => {
    Digit.UserService.setType("employee");
  }, []);

  sourceUrl = "https://s3.ap-south-1.amazonaws.com/egov-qa-assets";

  return (
    <div className="employee">
      <Routes>
        <Route path="user/*" element={
          <Fragment>
            {/* Fragment needed because we have multiple elements at root level */}
            {isUserProfile && (
              <TopBarSideBar
                t={t}
                stateInfo={stateInfo}
                userDetails={userDetails}
                CITIZEN={CITIZEN}
                cityDetails={cityDetails}
                mobileView={mobileView}
                handleUserDropdownSelection={handleUserDropdownSelection}
                logoUrl={logoUrl}
                showSidebar={isUserProfile ? true : false}
                showLanguageChange={!showLanguageChange}
              />
            )}
            <div
              className={isUserProfile ? `grounded-container sv-employee-profile${mobileView ? "" : " sv-employee-profile-desktop"}` : "loginContainer sv-employee-login"}
            >
              <div className="loginnn">
                <div className="login-logo-wrapper">
                  <div className="logoNiua"></div>
                </div>
                <picture>
                  <source
                    id="backgroung-login"
                    media="(min-width: 950px)"
                    srcSet="https://nugp-assets.s3.ap-south-1.amazonaws.com/nugp+asset/Banner+UPYOG+(1920x1080).jpg"
                  />
                  <source
                    media="(min-width: 250px)"
                    srcSet="https://nugp-assets.s3.ap-south-1.amazonaws.com/nugp+asset/Banner+UPYOG+%28500x900%29.jpg"
                  />
                  <img
                    src="https://nugp-assets.s3.ap-south-1.amazonaws.com/nugp+asset/Banner+UPYOG+(1920x1080).jpg"
                    alt="imagealttext"
                    className="sv-employee-login-banner" hidden={window.location.href.includes("user/profile")}
                  />
                </picture>

                <Routes>
                  <Route path="login" element={<EmployeeLogin />} />
                  <Route path="forgot-password" element={<ForgotPassword />} />
                  <Route path="change-password" element={<ChangePassword />} />

                  <Route
                    path="profile"
                    element={
                      <PrivateRoute>
                        <UserProfile stateCode={stateCode} userType={"employee"} cityDetails={cityDetails} />
                      </PrivateRoute>
                    }
                  />

                  <Route
                    path="error"
                    element={
                      <ErrorComponent
                        initData={initData}
                        goToHome={() => {
                          navigate("/sv-ui/employee");
                        }}
                      />
                    }
                  />

                  {/* OLD: <Route path={`${path}/user/language-selection`}><LanguageSelection /></Route> */}
                  <Route path="language-selection" element={<LanguageSelection />} />
                  <Route path="*" element={<Navigate to="language-selection" replace />} />

                </Routes>
                {/* OLD: </Switch> */}
              </div>
            </div>
          </Fragment>
        } />

        <Route path="*" element={
          <Fragment>

            <TopBarSideBar
              t={t}
              stateInfo={stateInfo}
              userDetails={userDetails}
              CITIZEN={CITIZEN}
              cityDetails={cityDetails}
              mobileView={mobileView}
              handleUserDropdownSelection={handleUserDropdownSelection}
              logoUrl={logoUrl}
              modules={modules}
            />
            <div className={`main ${DSO ? "m-auto" : ""}`}>
              <div className="employee-app-wrapper">
                <ErrorBoundary initData={initData}>
                  <AppModules stateCode={stateCode} userType="employee" modules={modules} appTenants={appTenants} />
                </ErrorBoundary>
              </div>

              <div className={`sv-employee-shell-footer${window.Digit.Utils.browser.isMobile() ? " sv-employee-footer-mobile" : ""}`}>
                <div className="sv-employee-footer-row">
                  <a
                    href="#"
                    target='_blank'
                  >
                    UPYOG License
                  </a>

                  <span className="upyog-copyright-footer sv-employee-footer-divider">|</span>
                  <span
                    className="upyog-copyright-footer"
                    onClick={() => { window.open('https://niua.in/', '_blank').focus(); }}
                  >
                    Copyright © 2022 National Institute of Urban Affairs
                  </span>
                </div>
                <div className="upyog-copyright-footer-web">
                  <span
                    onClick={() => { window.open('https://niua.in/', '_blank').focus(); }}
                  >
                    Copyright © 2022 National Institute of Urban Affairs
                  </span>
                </div>
              </div>
            </div>
          </Fragment>
        } />

      </Routes>
    </div>
  );
};
export default EmployeeApp;
