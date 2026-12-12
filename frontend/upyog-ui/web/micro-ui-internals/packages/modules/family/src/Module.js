import React from "react";
import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import CitizenApp from "./index";
import EmployeeApp from "./pages/employee";
import FAMILYCard from "./components/FAMILYCard";
import ProfileInbox from "./pages/employee/Inbox";
import ApplicationDetails from "./pages/employee/ApplicationDetails";
import SearchApp from "./pages/employee/SearchApp";
import FamilyDesktopInbox from "./components/FamilyDesktopInbox";
import { TableConfig as FamilyInboxTableConfig } from "./config/inbox-table-config";

import AadhaarVerificationModal from "./verifications/AadhaarVerificationModal";
import JoinExistingFamily from "./familyFeatureComponents/JoinExistingFamily";
import FamilyJoinedResponse from "./familyFeatureComponents/FamilyJoinedResponse";
import FoundFamily from "./familyFeatureComponents/FoundFamily";
import VerifyProfile from "./verifications/ProfileVerify";
import AddFamilyMember from "./familyFeatureComponents/AddFamilyMember";
import FamilyMemberVerified from "./familyFeatureComponents/FamilyMemberVerified";
import FamilyMemberAdded from "./familyFeatureComponents/FamilyMemberAdded";
import FamilyCreatedResponse from "./familyFeatureComponents/FamilyCreatedResponse";
import FamilyDashboard from "./familyFeatureComponents/FamilyDashboard";
import FamilyCreate from "./ppp";
import CreateProfile from "./ppp/CreateProfile";
import IncomeDetails from "./ppp/IncomeDetails";
import VehicleDetails from "./ppp/VehicleDetails";
import OtherDetails from "./ppp/OtherDetails";
import PropertyDetails from "./ppp/PropertyDetails/PropertyDetails";
import { EnhancedReport } from "@nudmcdgnpm/digit-ui-module-reports";
import FamilyDetails from "./ppp/FamilyDetails";
import FamilyCheckPage from "./ppp/FamilyCheckPage";
import FamilyInfoPage from "./ppp/FamilyInfoPage";
import FamilyPreviewDetails from "./ppp/FamilyPreviewDetails";
import FamilySelfAttested from "./ppp/FamilySelfAttested";
import SubmitFamily from "./ppp/SubmitFamily";




/**
 * Profile and Family Service root entry module component.
 * Directs execution to EmployeeApp or CitizenApp based on authenticated userType.
 *
 * @param {Object} props - Module properties.
 * @param {string} props.stateCode - State / ULB code.
 * @param {string} props.userType - Authenticated user role type (employee | citizen).
 * @param {Array<Object>} props.tenants - Tenant metadata list.
 * @returns {React.ReactElement} Active app container view.
 */
export const FAMILYModule = ({ stateCode, userType, tenants }) => {
  const { path, url } = Digit.Hooks.useModuleBasePath();
  const moduleCode = "FAMILY";
  const language = Digit.StoreData.getCurrentLanguage();
  const { isLoading, data: store } = Digit.Services.useStore({ stateCode, moduleCode, language });

  Digit.SessionStorage.set("FAMILY_TENANTS", tenants);

  // Employee tenant specific localization
  React.useEffect(() => {
    if (userType === "employee") {
      Digit.LocalizationService.getLocale({
        modules: [`rainmaker-${Digit.ULBService.getCurrentTenantId()}`],
        locale: Digit.StoreData.getCurrentLanguage(),
        tenantId: Digit.ULBService.getCurrentTenantId(),
      });
    }
  }, [userType]);

  if (isLoading) {
    return <Loader />;
  }

  if (userType === "employee") {
    return <EmployeeApp path={path} url={url} userType={userType} />;
  } else {
    return <CitizenApp />;
  }
};

// Registering all components to be used in the module
const componentsToRegister = {
FAMILYModule,
AadhaarVerificationModal,
JoinExistingFamily,
FamilyJoinedResponse,
FoundFamily,
VerifyProfile,
AddFamilyMember,
FamilyMemberVerified,
FamilyMemberAdded,
FamilyCreatedResponse,
FamilyDashboard,
FamilyCreate,
CreateProfile,
IncomeDetails,
VehicleDetails,
OtherDetails,
PropertyDetails,
EmployeeApp,
FAMILYCard,
ProfileInbox,
ApplicationDetails,
ProfileSearchApp: SearchApp,
FamilyDesktopInbox,
FamilyInboxTableConfig,
EnhancedReport,
FamilyDetails,
FamilyCheckPage,
FamilyInfoPage,
FamilyPreviewDetails,
FamilySelfAttested,
SubmitFamily
};

export const initFAMILYComponents = () => {
    Object.entries(componentsToRegister).forEach(([key, value]) => {
        Digit.ComponentRegistryService.setComponent(key, value);
    });
};
