import React, { useEffect, useRef, useState } from "react";
import { Routes, Route, Navigate, useLocation } from "react-router-dom";
import EmployeeApp from "./pages/employee";
import CitizenApp from "./pages/citizen";
import LogoutDialog from "./components/Dialog/LogoutDialog";

/**
 * DigitApp
 *
 * Renders the citizen and employee application routes and detects when an
 * authenticated user opens the area for the other account type. It shows a
 * logout confirmation dialog and, when the user confirms, clears the current
 * session and redirects to the area they chose. Canceling the dialog keeps
 * the user in their current area.
 *
 * @param {Object} props
 * @param {string} props.stateCode - State tenant code used by the application.
 * @param {Array} props.modules - Modules enabled for the current state.
 * @param {Array} props.appTenants - Tenants available to the application.
 * @param {string} props.logoUrl - Logo URL used in the application layout.
 * @param {Object} props.initData - Initialization data for the application.
 * @returns {JSX.Element} The routed citizen or employee application.
 */

export const DigitApp = ({ stateCode, modules, appTenants, logoUrl, initData }) => {
  const location = useLocation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const navigateRef = useRef(navigate);
  navigateRef.current = navigate;
  const { pathname } = location;
  const previousPathRef = useRef(pathname);
  const [pendingArea, setPendingArea] = useState(null);

  const innerWidth = window.innerWidth;
  const cityDetails = Digit.ULBService.getCurrentUlb();
  const userDetails = Digit.UserService.getUser();
  const isAuthenticated = Boolean(userDetails?.info && userDetails?.access_token);

  useEffect(() => {
    const previousPath = previousPathRef.current;
    const previousArea = previousPath?.includes("/employee/") || previousPath?.endsWith("/employee") ? "employee" : "citizen";
    const currentArea = pathname?.includes("/employee/") || pathname?.endsWith("/employee") ? "employee" : "citizen";
    const loggedInAsCitizen = userDetails?.info?.type === "CITIZEN";
    // A Workbench admin previewing a citizen theme stays on the citizen pages with their employee login.
    const isCitizenThemePreview =
      currentArea === "citizen" && Digit.UserService.hasAccess(["CONFIG_ADMIN"]) && Boolean(Digit.ThemeService.getPreviewThemeId());
    const accountAreaMismatch = currentArea === "employee" ? loggedInAsCitizen : !loggedInAsCitizen && !isCitizenThemePreview;

    if (isAuthenticated && (previousArea !== currentArea || accountAreaMismatch)) {
      setPendingArea(currentArea);
      const returnPath = previousArea !== currentArea
        ? previousPath
        : loggedInAsCitizen
          ? "/upyog-ui/citizen"
          : "/upyog-ui/employee";
      // Track the destination before navigation so the next effect run does not
      // interpret the corrective redirect as another area switch.
      previousPathRef.current = returnPath;
      navigateRef.current(returnPath, { replace: true });
      return;
    }

    previousPathRef.current = pathname;
  }, [isAuthenticated, pathname, userDetails?.info?.type]);

  /** Closes the area-switch prompt and keeps the user in their current area. */
  const cancelAreaSwitch = () => setPendingArea(null);

  /** Logs out the current account and redirects to the login area the user selected. */
  const confirmAreaSwitch = () => {
    if (!pendingArea) return;
    const loginPath = pendingArea === "employee" ? "/upyog-ui/employee/user/login" : "/upyog-ui/citizen";
    Digit.UserService.logout(loginPath);
  };
  const { data: storeData } = Digit.Hooks.useStore.getInitData();
  const { stateInfo } = storeData || {};
  const DSO = Digit.UserService.hasAccess(["FSM_DSO"]);
  let CITIZEN = userDetails?.info?.type === "CITIZEN" || !window.location.pathname.split("/").includes("employee") ? true : false;
// console.log("DigitAppDigitAppDigitApp",stateCode, modules, appTenants, logoUrl, initData)
  if (window.location.pathname.split("/").includes("employee")) CITIZEN = false;

  Digit.Hooks.useThemeConfig();

  useEffect(() => {
    // 🔹 scroll to top on route change (replaces history.listen)
    window?.scrollTo({ top: 0, left: 0, behavior: "smooth" });

    if (!pathname?.includes("application-details")) {
      if (!pathname?.includes("inbox")) {
        Digit.SessionStorage.del("fsm/inbox/searchParams");
      }
      if (pathname?.includes("search")) {
        Digit.SessionStorage.del("fsm/search/searchParams");
      }
    }
    if (!pathname?.includes("dss")) {
      Digit.SessionStorage.del("DSS_FILTERS");
    }
    if (!pathname?.includes("landing")) {
      Digit.SessionStorage.del("DSS_FILTERS_CUMILATIVETRANSACTIONS");
    }
    if (pathname?.toString() === "/upyog-ui/employee") {
      Digit.SessionStorage.del("SEARCH_APPLICATION_DETAIL");
      Digit.SessionStorage.del("WS_EDIT_APPLICATION_DETAILS");
    }
    if (pathname?.toString() === "/upyog-ui/citizen" || pathname?.toString() === "/upyog-ui/employee") {
      Digit.SessionStorage.del("WS_DISCONNECTION");
    }
  }, [pathname]);

  const handleUserDropdownSelection = (option) => {
    option.func();
  };

  const mobileView = innerWidth <= 640;
  let sourceUrl = `${window.location.origin}/citizen`;
  const commonProps = {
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
  };
  return (
    <>
    <Routes>
      <Route
        path="/upyog-ui/employee/*"
        element={<EmployeeApp {...commonProps} />}
      />
      <Route
        path="/upyog-ui/citizen/*"
        element={<CitizenApp {...commonProps} />}
      />
      <Route
        path="*"
        element={<Navigate to="/upyog-ui/citizen" />}
      />
    </Routes>
    {pendingArea && (
      <LogoutDialog
        onSelect={confirmAreaSwitch}
        onCancel={cancelAreaSwitch}
        onDismiss={cancelAreaSwitch}
        switchFrom={userDetails?.info?.type === "CITIZEN" ? "citizen" : "employee"}
      />
    )}
    </>
  );
};
