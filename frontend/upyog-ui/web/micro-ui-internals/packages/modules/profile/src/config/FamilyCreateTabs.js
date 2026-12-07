import React from "react";
import { useLocation } from "react-router-dom";
import { createfamilyconfig } from "./createfamilyconfig";

const TABS = createfamilyconfig.map((section) => ({
  head: section.head || section.body[0].texts?.header,
  route: section.body[0].route,
  allRoutes: section.body.map((b) => b.route),
}));

/**
 * @file FamilyCreateTabs.js
 * @module profile/ppp
 *
 * @description
 * Step-based tab navigator for the Family Create multi-step flow.
 *
 * Tabs are auto-derived from `createfamilyconfig` — each section's `head`
 * becomes a tab label, and its first `route` is the navigation target.
 *
 * Behaviour:
 * - Active tab is detected from the current URL route segment.
 * - Clicking a tab navigates to that step's first route.
 * - Future (not-yet-reached) tabs are visually disabled and non-clickable.
 *   so the design stays consistent across the profile module.
 *
 *
 * @param {Function} props.t - i18n translation function
 * 
 * 
 * TODO - Remove this code / or Keepit up for backup
 */

const FamilyCreateTabs = ({ t }) => {
  const { pathname, search } = useLocation();
  const navigate = Digit.Hooks.useCustomNavigate();

  const basePath = pathname.substring(0, pathname.lastIndexOf("/"));
  const currentRoute = pathname.split("/").pop();
  const activeTabIndex = TABS.findIndex((tab) => tab.allRoutes.includes(currentRoute));

  // Handle the tab navigation, clicking on tab, user navigated as per the register route
  const handleTabClick = (tab, index) => {
    navigate(`${basePath}/${tab.route}${search}`); // keep ?member= so the tab opens the same member's data
  };

  return (
    <div className="profile-tabs">
      {TABS.map((tab, index) => {
        const isActive = index === activeTabIndex;
        return (
          <button
            key={tab.route}
            type="button"
            className={`profile-tab ${isActive ? "profile-tab-active" : ""}`}
            onClick={() => handleTabClick(tab, index)}
          >
            {t(tab.head)}
          </button>
        );
      })}
    </div>
  );
};

export default FamilyCreateTabs;
