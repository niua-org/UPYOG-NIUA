import {CardHeader,CardSectionHeader,CheckBox,DeleteIcon,LinkButton,ProfileUpdateConsentModal,Row,StatusTable,SubmitBar} from "@nudmcdgnpm/digit-ui-react-components";
import React, { useState } from "react";
import { useTranslation } from "react-i18next";
import ADSDocument from "../../../pageComponents/ADSDocument";
import ApplicationTable from "../../../components/ApplicationTable";
import BookingSidebar from "./BookingSidebar";

const CheckPage = ({ onEdit, onBack, pending = false, onSubmit, value = {}, desktopTimer }) => {
  const { t } = useTranslation();
  const [params, setParams] = Digit.Hooks.useSessionStorage("ADS_CREATE", {});
  const { applicant, adslist, documents, address } = value;

  const handleDelete = (idxToRemove) => {
    const updatedParams = { ...params };
    if (updatedParams?.adslist?.cartDetails) {
      updatedParams.adslist.cartDetails = updatedParams.adslist.cartDetails.filter((_, idx) => idx !== idxToRemove);
    }
    setParams(updatedParams);
  };

  const columns = [
    { Header: `${t("ADS_TYPE")}`, accessor: "addType" },
    { Header: `${t("ADS_LOCATION")}`, accessor: "location" },
    { Header: `${t("ADS_FACE_AREA")}`, accessor: "faceArea" },
    {
      Header: t("ADS_NIGHT_LIGHT"),
      accessor: "nightLight",
      Cell: ({ value: nightLight }) => <div>{nightLight ? t("Yes") : t("No")}</div>,
    },
    { Header: `${t("ADS_DATE")}`, accessor: "bookingDate" },
    {
      Header: t("DELETE_KEY"),
      accessor: "delete",
      Cell: ({ row }) => (
        <button type="button" onClick={() => handleDelete(row.index)}>
          <DeleteIcon className="delete ads-check-page-icon-action-ml-md" fill="var(--primary-main)" />
        </button>
      ),
    },
  ];

  const adslistRows =
    params?.adslist?.cartDetails?.map((slot) => ({
      addType: slot.addType,
      location: slot.location,
      faceArea: slot.faceArea,
      nightLight: slot.nightLight,
      bookingDate: slot.bookingDate,
    })) || [];
  const [agree, setAgree] = useState(false);
  const [showConsentModal, setShowConsentModal] = useState(false);
  const user = Digit.UserService.getUser()?.info;
  // Prompt to update the user profile if the applicant email differs from the original user email.
  const isCitizenDetailsModified = (applicant?.emailId || "") !== (applicant?.originalEmailId ?? user?.emailId ?? "");

  const handleSubmitClick = () => {
    if (isCitizenDetailsModified) {
      setShowConsentModal(true);
    } else {
      onSubmit({ updateProfileConsent: false, isEmailModified: false });
    }
  };

  return (
    <>
      <div className="ads-flow-actions ads-flow-heading">
        <div>
          <CardHeader>{t("ADS_SUMMARY")}</CardHeader>
          <p>{t("ADS_CHECK_CHECK_YOUR_ANSWERS_TEXT")}</p>
        </div>
        {desktopTimer}
      </div>
      <div className="ads-flow-columns">
        <div>
          <section className="ads-flow-card">
            <div className="ads-flow-card-heading ads-flow-actions">
              <CardSectionHeader>{t("ADS_APPLICANT_DETAILS")}</CardSectionHeader>
              <LinkButton label={t("CS_COMMON_EDIT")} className="ads-flow-link" onClick={() => onEdit("applicant-details")} />
            </div>
            <div className="ads-flow-panel">
              <StatusTable>
                {[
                  ["ADS_APPLICANT_NAME", applicant?.applicantName],
                  ["ADS_MOBILE_NUMBER", applicant?.mobileNumber],
                  ["ADS_ALT_MOBILE_NUMBER", applicant?.alternateNumber],
                  ["ADS_EMAIL_ID", applicant?.emailId],
                ].map(([label, val], index, arr) => (
                  <Row
                    key={label}
                    label={t(label)}
                    text={val == null || val === "" ? t("CS_NA") : val}
                    last={index === arr.length - 1}
                  />
                ))}
              </StatusTable>
            </div>
          </section>

          <section className="ads-flow-card">
            <div className="ads-flow-card-heading ads-flow-actions">
              <CardSectionHeader>{t("ADS_ADDRESS_DETAILS")}</CardSectionHeader>
              <LinkButton label={t("CS_COMMON_EDIT")} className="ads-flow-link" onClick={() => onEdit("address-details")} />
            </div>
            <div className="ads-flow-panel">
              <StatusTable>
                {[
                  ["ADS_HOUSE_NO", address?.houseNo],
                  ["ADS_HOUSE_NAME", address?.houseName],
                  ["ADS_STREET_NAME", address?.streetName],
                  ["ADS_ADDRESS_LINE1", address?.addressLine1],
                  ["ADS_ADDRESS_LINE2", address?.addressLine2],
                  ["ADS_LANDMARK", address?.landmark],
                  ["ADS_CITY", address?.city?.city?.name || address?.city?.name],
                  ["ADS_LOCALITY", address?.locality?.i18nKey ? t(address.locality.i18nKey) : ""],
                  ["ADS_WARD", address?.ward],
                  ["ADS_ADDRESS_PINCODE", address?.pincode],
                ].map(([label, val], index, arr) => (
                  <Row
                    key={label}
                    label={t(label)}
                    text={val == null || val === "" ? t("CS_NA") : val}
                    last={index === arr.length - 1}
                  />
                ))}
              </StatusTable>
            </div>
          </section>

          <section className="ads-flow-card">
            <div className="ads-flow-card-heading ads-flow-actions">
              <CardSectionHeader>{t("ADS_CART_DETAILS")}</CardSectionHeader>
            </div>
            <div className="ads-flow-panel ads-flow-table">
              <ApplicationTable
                t={t}
                data={adslistRows}
                columns={columns}
                getCellProps={() => ({
                  style: { minWidth: "120px", padding: "10px 12px", fontSize: "14px" },
                })}
                isPaginationRequired={false}
                totalRecords={params?.adslist?.cartDetails?.length || 0}
              />
            </div>
          </section>

          <section className="ads-flow-card">
            <div className="ads-flow-card-heading ads-flow-actions">
              <CardSectionHeader>{t("ADS_DOCUMENTS_DETAILS")}</CardSectionHeader>
              <LinkButton label={t("CS_COMMON_EDIT")} className="ads-flow-link" onClick={() => onEdit("document-details")} />
            </div>
            <div className="ads-flow-panel">
              {documents?.documents?.map((doc, idx) => (
                <ADSDocument value={value} Code={doc?.documentType} index={idx} key={doc?.documentType || idx} />
              ))}
            </div>
          </section>

          <section className="ads-flow-card ads-flow-panel">
            <CheckBox
              label={t("ADS_FINAL_DECLARATION_MESSAGE")}
              onChange={() => setAgree(!agree)}
              checked={agree}
              styles={{ height: "auto", marginBottom: "16px" }}
            />
            <div className="ads-flow-actions ads-flow-form-actions">
              <SubmitBar
                className="ads-flow-primary"
                label={t("ADS_COMMON_BUTTON_SUBMIT")}
                disabled={!agree || pending}
                onSubmit={handleSubmitClick}
              />
            </div>
          </section>
        </div>
        <BookingSidebar adslist={adslist} t={t} onSearch={onBack} />
      </div>

      <ProfileUpdateConsentModal
        t={t}
        open={showConsentModal}
        header="ADS_APPLICANT_DETAILS"
        message="CORE_COMMON_UPDATE_PROFILE_CONFIRM"
        isDisabled={pending}
        onClose={() => setShowConsentModal(false)}
        onDecline={() => {
          setShowConsentModal(false);
          onSubmit({ updateProfileConsent: false, isEmailModified: true });
        }}
        onConfirm={() => {
          setShowConsentModal(false);
          onSubmit({ updateProfileConsent: true, isEmailModified: true });
        }}
      />
    </>
  );
};
export default CheckPage;
