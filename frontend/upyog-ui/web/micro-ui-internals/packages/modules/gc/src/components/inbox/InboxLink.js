import { Card, PTIcon } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";


/**
 * InboxLinks Component
 * 
 * Renders a card displaying dynamic links related to the GC service on the inbox sidebar.
 * Links are filtered based on the provided `businessService` and the current user's roles.
 * Displays links such as "New Application" and "Search Application".
 * 
 * Props:
 * - `parentRoute`: Base route path for constructing navigation URLs
 * - `businessService`: The business service identifier used to filter applicable links
 */
const InboxLinks = ({ parentRoute, businessService }) => {
  const { t } = useTranslation();

  const allLinks = [
    {
      text: "GC_NEW_APPLICATION",
      link: "/upyog-ui/employee/gc/new-application",
      businessService: "garbage-service",
      roles: ["GC_CEMP"],
    },
    {
      text: "GC_APPLICATION_SEARCH",
      link: `/upyog-ui/employee/gc/search`,
      businessService: "garbage-service",
      roles: [],
    }
  ];

  const [links, setLinks] = useState([]);

  const { roles: userRoles } = Digit.UserService.getUser().info;

  useEffect(() => {
    let linksToShow = allLinks
      .filter((e) => e.businessService === businessService || businessService === "GC")
      .filter(({ roles }) => roles.some((e) => userRoles.map(({ code }) => code).includes(e)) || !roles?.length);
    setLinks(linksToShow);
  }, []);

  const linkLabel = (key) => {
    const value = t(key);
    if (value && value !== key) return value;
    if (key === "GC_APPLICATION_SEARCH") return "Search application";
    if (key === "GC_NEW_APPLICATION") return "New application";
    return key;
  };

  const GetLogo = () => (
    <div className="header">
      <span className="logo">
        <PTIcon />
      </span>{" "}
      <span className="text">{t("GC_MODULE_NAME")}</span>
    </div>
  );

  return (
    // <Card className="custom-style" className="employeeCard filter inboxLinks">
    <Card className="employeeCard filter inboxLinks">
      <div className="complaint-links-container">
        {GetLogo()}
        {/* <div className="custom-style" className="body"> */}
        <div className="body">
          {links.map(({ link, text, hyperlink = false, roles = [] }, index) => {
            return (
              <span className="link" key={index}>
                {hyperlink ? <a href={link}>{linkLabel(text)}</a> : <Link to={link}>{linkLabel(text)}</Link>}
              </span>
            );
          })}
        </div>
      </div>
    </Card>
  );
};

export default InboxLinks;