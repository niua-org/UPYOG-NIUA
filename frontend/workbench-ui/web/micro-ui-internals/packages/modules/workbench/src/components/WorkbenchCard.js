import { EmployeeModuleCard, WorksMgmtIcon, ThemeBrandIcon, OrganisationIcon } from "@upyog/workbench-ui-react-components";
import React from "react";
import { useTranslation } from "react-i18next";

const ROLES = {
  LOCALISATION: ["EMPLOYEE", "SUPERUSER", "EMPLOYEE_COMMON", "LOC_ADMIN"],
  MDMS: ["MDMS_ADMIN", "EMPLOYEE", "SUPERUSER"],
  WORKFLOW: ["MDMS_ADMIN", "EMPLOYEE", "SUPERUSER", "EMPLOYEE_COMMON", "LOC_ADMIN"]
};

// Mukta Overrriding the Works Home screen card
const WorkbenchCard = () => {
  if (!Digit.Utils.didEmployeeHasAtleastOneRole(Object.values(ROLES).flatMap((e) => e))) {
    return null;
  }

  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCurrentTenantId();

  const filterLinksByRole = (items) =>
    items.filter((link) => (link?.roles && link?.roles?.length > 0 ? Digit.Utils.didEmployeeHasAtleastOneRole(link?.roles) : true));

  const workbenchLinks = filterLinksByRole([
    {
      label: t("ACTION_TEST_MDMS"),
      link: `/${window?.contextPath}/employee/workbench/manage-master-data`,
      roles: ROLES.MDMS,
    },
    {
      label: t("ACTION_TEST_LOCALISATION"),
      link: `/${window?.contextPath}/employee/workbench/localisation-search`,
      roles: ROLES.LOCALISATION,
    },
    {
      label: t("ACTION_TEST_APPLY_WORKFLOW"),
      link: `/${window?.contextPath}/employee/workbench/apply-workflow`,
      roles: ROLES.WORKFLOW,
    },
    {
      label: t("ACTION_TEST_FORM_BUILDER"), // Form Builder for Employee
      link: `/${window?.contextPath}/employee/workbench/form-builder`,
      roles: ROLES.MDMS,
    },
  ]);

  const themeBuilderLinks = filterLinksByRole([
    {
      label: t("WBH_Employee_ThemeBuilder"), // Theme Configuration for Employee
      link: `/${window?.contextPath}/employee/workbench/theme-builder`,
      roles: ROLES.MDMS,
    },
    {
      label: t("WBH_THEME_CONFIGURATION"), // Theme Configuration
      link: `/${window?.contextPath}/employee/workbench/theme-configuration`,
      roles: ROLES.MDMS,
    },
  ]);

  const onboardingLinks = filterLinksByRole([
    {
      label: t("WBH_ONBOARDING_CONTENT_CONFIG"), // Onboarding Content Configuration
      link: `/${window?.contextPath}/employee/workbench/onboarding-common-content`,
      roles: ROLES.MDMS,
    },
    {
      label: t("WBH_ONBOARDING_LOGIN_CONFIG"), // Onboarding Login Configuration
      link: `/${window?.contextPath}/employee/workbench/onboarding-login-configuration`,
      roles: ROLES.MDMS,
    },
  ]);

  // [2026-12-11] Split Workbench home view into 3 cards in the same row (Workbench, Theme Builder, Onboarding)
  // with distinct icons while keeping existing role checks and routes unchanged.
  const cards = [
    {
      Icon: <WorksMgmtIcon />,
      moduleName: t("ACTION_TEST_WORKBENCH"),
      kpis: [],
      links: workbenchLinks,
    },
    {
      Icon: <ThemeBrandIcon fill="white" />,
      moduleName: t("WBH_THEME_BUILDER") === "WBH_THEME_BUILDER" ? "Theme Builder" : t("WBH_THEME_BUILDER"),
      kpis: [],
      links: themeBuilderLinks,
    },
    {
      Icon: <OrganisationIcon />,
      moduleName: t("WBH_ONBOARDING_CONFIG") === "WBH_ONBOARDING_CONFIG" ? "Onboarding" : t("WBH_ONBOARDING_CONFIG"),
      kpis: [],
      links: onboardingLinks,
    },
  ].filter((card) => card.links.length > 0);

  return (
    <>
      {cards.map((cardProps, index) => (
        <EmployeeModuleCard key={index} {...cardProps} />
      ))}
    </>
  );
};

export default WorkbenchCard;
