import React from "react";
import { useTranslation } from "react-i18next";
import { Card, CardHeader, CardSubHeader, CardText, SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * FamilyInfoPage
 *
 * Static informational page shown before the Create Family / Join Family flow.
 * Tells the citizen which documents to keep handy — same pattern as PTRServiceDoc.
 *
 * All text is localized via t(). No API calls, no session reads.
 *
 * Route: /upyog-ui/citizen/profile/family-info
 * Used as: standalone page navigated to from FamilyDashboard / ProfileDetails
 */

const DOCS = [
  {
    headingKey: "FAMILY_INFO_DOC_IDENTITY_HEADING",
    items: [
      "FAMILY_INFO_DOC_AADHAAR",
      "FAMILY_INFO_DOC_VOTER_ID",
      "FAMILY_INFO_DOC_PASSPORT",
      "FAMILY_INFO_DOC_DRIVING_LICENSE",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_DOB_HEADING",
    items: [
      "FAMILY_INFO_DOC_BIRTH_CERTIFICATE",
      "FAMILY_INFO_DOC_MATRIC_CERTIFICATE",
      "FAMILY_INFO_DOC_SCHOOL_LEAVING",
      "FAMILY_INFO_DOC_PASSPORT_DOB",
      "FAMILY_INFO_DOC_ELECTORAL_ROLL",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_ADDRESS_HEADING",
    items: [
      "FAMILY_INFO_DOC_ELECTRICITY_BILL",
      "FAMILY_INFO_DOC_RATION_CARD",
      "FAMILY_INFO_DOC_BANK_PASSBOOK",
      "FAMILY_INFO_DOC_RENT_AGREEMENT",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_CASTE_HEADING",
    noteKey: "FAMILY_INFO_DOC_CASTE_NOTE",
    items: [
      "FAMILY_INFO_DOC_CASTE_CERTIFICATE",
      "FAMILY_INFO_DOC_OBC_CERTIFICATE",
      "FAMILY_INFO_DOC_SC_ST_CERTIFICATE",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_DISABILITY_HEADING",
    noteKey: "FAMILY_INFO_DOC_DISABILITY_NOTE",
    items: [
      "FAMILY_INFO_DOC_DISABILITY_CERTIFICATE",
      "FAMILY_INFO_DOC_DISABILITY_UDID_CARD",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_DEATH_HEADING",
    noteKey: "FAMILY_INFO_DOC_DEATH_NOTE",
    items: [
      "FAMILY_INFO_DOC_FATHER_DEATH_CERT",
      "FAMILY_INFO_DOC_MOTHER_DEATH_CERT",
      "FAMILY_INFO_DOC_SPOUSE_DEATH_CERT",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_MARITAL_HEADING",
    noteKey: "FAMILY_INFO_DOC_MARITAL_NOTE",
    items: [
      "FAMILY_INFO_DOC_MARRIAGE_CERTIFICATE",
      "FAMILY_INFO_DOC_DIVORCE_CERTIFICATE",
    ],
  },
  {
    headingKey: "FAMILY_INFO_DOC_VOTER_HEADING",
    noteKey: "FAMILY_INFO_DOC_VOTER_NOTE",
    items: [
      "FAMILY_INFO_DOC_VOTER_CARD",
      "FAMILY_INFO_DOC_VOTER_ERO_LETTER",
    ],
  },
];

const FamilyInfoPage = ({ onSelect }) => {
  const { t } = useTranslation();

  return (
    <React.Fragment>
      <Card>
        <CardHeader>{t("FAMILY_INFO_PAGE_HEADER")}</CardHeader>

        <CardText className="primaryColor">{t("FAMILY_INFO_PAGE_SUBTEXT")}</CardText>
        <CardText className="primaryColor">{t("FAMILY_INFO_PAGE_FORMAT_NOTE")}</CardText>

        {DOCS.map(({ headingKey, noteKey, items }, idx) => (
          <div key={headingKey}>
            <CardSubHeader>
              {idx + 1}. {t(headingKey)}
            </CardSubHeader>
            {noteKey && (
              <CardText className="primaryColor" style={{ fontStyle: "italic", marginBottom: 4 }}>
                {t(noteKey)}
              </CardText>
            )}
            {items.map((itemKey, i) => (
              <CardText key={itemKey} className="primaryColor">
                {String.fromCharCode(97 + i)}. {t(itemKey)}
              </CardText>
            ))}
          </div>
        ))}

        <SubmitBar label={t("FAMILY_INFO_PAGE_NEXT_BTN")} onSubmit={onSelect} />
      </Card>
    </React.Fragment>
  );
};

export default FamilyInfoPage;