import React from "react";
import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import CitizenApp from "./index";
import ProfileDetails from "./components/ProfileDetails";
import EditProfile from "./components/EditProfile";
import EditProfileForm from "./components/EditProfileForm";
import EditAddress from "./components/EditAddress";
import EditDocuments from "./components/EditDocuments";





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
export const PROFILEModule = ({ stateCode, userType, tenants }) => {
  const { path, url } = Digit.Hooks.useModuleBasePath();
  const moduleCode = "PROFILE";
  const language = Digit.StoreData.getCurrentLanguage();
  const { isLoading, data: store } = Digit.Services.useStore({ stateCode, moduleCode, language });

  Digit.SessionStorage.set("PROFILE_TENANTS", tenants);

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

  return <CitizenApp />;
};

// Registering all components to be used in the module
const componentsToRegister = {
PROFILEModule,
ProfileDetails,
EditProfile,
EditProfileForm,
EditAddress,
EditDocuments
};

export const initPROFILEComponents = () => {
    Object.entries(componentsToRegister).forEach(([key, value]) => {
        Digit.ComponentRegistryService.setComponent(key, value);
    });
};