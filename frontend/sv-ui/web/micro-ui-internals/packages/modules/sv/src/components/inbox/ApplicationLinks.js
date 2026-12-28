import { Card, ShippingTruck } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";

const ApplicationLinks = ({ isMobile, classNameForMobileView = "" }) => {
  const { t } = useTranslation();

  const allLinks = [
    {
      text: t("SV_TITLE_NEW_REGISTRATION"),
      link: "/sv-ui/employee/sv/apply",
    }
  ];

  const [links, setLinks] = useState([]);

  const { roles } = Digit.UserService.getUser().info;

  const hasAccess = (accessTo) => {
    return roles.filter((role) => accessTo.includes(role.code)).length;
  };

  useEffect(() => {
    let linksToShow = [];
    allLinks.forEach((link) => {
      if (link.accessTo) {
        if (hasAccess(link.accessTo)) {
          linksToShow.push(link);
        }
      } else {
        linksToShow.push(link);
      }
    });
    setLinks(linksToShow);
  }, []);

  const GetLogo = () => (
    <div className="header">
      <span className="logo">
        <ShippingTruck />
      </span>{" "}
      <span className="text">{t("ES_TITLE_SV_REGISTRATION")}</span>
      {isMobile && links.map(({ link, text }) => (
        <Link key={link} to={link} className="sv-inbox-registration-add" aria-label={text} title={text}>
          <span aria-hidden="true">+</span>
        </Link>
      ))}
    </div>
  );

  return (
    <Card className="employeeCard filter sv-inbox-registration">
      <div className={`complaint-links-container ${classNameForMobileView}`}>
        {GetLogo()}
        {!isMobile && <div className="body">
          {links.map(({ link, text }, index) => (
            <span className="link" key={index}>
              <Link to={link}>{text}</Link>
            </span>
          ))}
        </div>}
      </div>
    </Card>
  );
};

export default ApplicationLinks;
