import {
  Modal,
  Loader, CloseSvg
} from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";
import { useTranslation } from "react-i18next";

const MODAL_HEADING_BY_SERVICE = {
  WS: { key: "NDC_PAY_DUE_AMOUNTS_WATER", fallback: "Pay Due Amounts for Water Connection" },
  "WS.ONE_TIME_FEE": { key: "NDC_PAY_DUE_AMOUNTS_WATER", fallback: "Pay Due Amounts for Water Connection" },
  TL: { key: "NDC_PAY_DUE_AMOUNTS_TL", fallback: "Pay Due Amounts for Trade License" },
  SW: { key: "NDC_PAY_DUE_AMOUNTS_SEWERAGE", fallback: "Pay Due Amounts for Sewerage Connection" },
  "SW.ONE_TIME_FEE": { key: "NDC_PAY_DUE_AMOUNTS_SEWERAGE", fallback: "Pay Due Amounts for Sewerage Connection" },
};

/**
 * Modal component displaying demand, collection, and balance breakdown for WS, SW, or TL dues
 * and allowing the user to proceed to payment collection.
 *
 * @param {Object} props - Component props.
 * @param {Function} props.setShowToast - Callback invoked to close the modal.
 * @param {Object} props.billData - Selected bill metadata (`consumerCode`, `businessService`, `tenantId`, `propertyId`).
 * @returns {JSX.Element} Dues breakdown modal.
 */
export const PayWSBillModal = ({ setShowToast, billData }) => {
  const { t } = useTranslation();
  const consumerCode = billData?.consumerCode;
  const businessService = billData?.businessService;
  const tenantId = billData?.tenantId;

  const tr = (key, fallback) => {
    const res = t(key);
    return res && res !== key ? res : fallback;
  };

  const { data: demandData, isLoading, isError } = Digit.Hooks.useDemandSearch({
    consumerCode,
    businessService,
    tenantId,
  });

  const closeModal = () => setShowToast();

  /**
   * Resolves the associated property ID (from `billData` or the user-scoped `sessionStorage` key),
   * persists it in `sessionStorage` for the current user when `uuid` is available, builds the employee
   * or citizen payment collection URL with URL-encoded query parameters, and opens it in a new browser tab.
   *
   * @returns {void}
   */
  const openPayment = () => {
    const isEmployee = window.location.href.includes("/employee");
    const userUuid = Digit.UserService.getUser()?.info?.uuid;
    const sessionKey = userUuid ? `NDC_LAST_PROPERTY_ID_${userUuid}` : null;
    const actualPropertyId =
      billData?.propertyId ||
      (sessionKey && typeof sessionStorage !== "undefined" && sessionStorage.getItem(sessionKey)) ||
      "";

    if (actualPropertyId && sessionKey && typeof sessionStorage !== "undefined") {
      sessionStorage.setItem(sessionKey, actualPropertyId);
    }

    const encodedTenantId = encodeURIComponent(tenantId || "");
    const rawCode = String(consumerCode || "");
    const isWnsWithSlash =
      rawCode.includes("/") &&
      (businessService === "WS" ||
        businessService === "SW" ||
        businessService === "WS.ONE_TIME_FEE" ||
        businessService === "SW.ONE_TIME_FEE");

    const pathConsumerCode = isEmployee
      ? encodeURIComponent(rawCode)
      : isWnsWithSlash
      ? rawCode.replace(/\//g, "+")
      : encodeURIComponent(rawCode);

    const wnsParam = isWnsWithSlash
      ? isEmployee
        ? "&workflow=WS"
        : `&workflow=WNS&consumerCode=${encodeURIComponent(rawCode.replace(/\//g, "+"))}`
      : "";

    const queryParams = actualPropertyId
      ? `?tenantId=${encodedTenantId}&propertyId=${encodeURIComponent(actualPropertyId)}&fromNDC=true${wnsParam}`
      : `?tenantId=${encodedTenantId}&fromNDC=true${wnsParam}`;

    const payPath = isEmployee
      ? `/upyog-ui/employee/payment/collect/${businessService}/${pathConsumerCode}/${encodedTenantId}${queryParams}`
      : `/upyog-ui/citizen/payment/collect/${businessService}/${pathConsumerCode}${queryParams}`;
    window.open(`${window.location.origin}${payPath}`, "_blank", "noopener,noreferrer");
  };

  const Heading = ({ label }) => <h1 className="heading-m">{label}</h1>;
  const CloseBtn = ({ onClick }) => <div className="icon-bg-secondary" onClick={onClick}><CloseSvg /></div>;

  const formatDate = (ts) => {
    const date = new Date(ts);
    return date.toLocaleDateString("en-GB");
  };

  const totals = {
    demandTax: 0,
    demandInterest: 0,
    demandPenalty: 0,
    collectionTax: 0,
    collectionInterest: 0,
    collectionPenalty: 0,
    balanceTax: 0,
    balanceInterest: 0,
    balancePenalty: 0
  };

  const getTableRows = () => {
    return demandData?.Demands?.map((demand, index) => {
      const period = `${formatDate(demand.taxPeriodFrom)} - ${formatDate(demand.taxPeriodTo)}`;

      let demandTax = 0, demandInterest = 0, demandPenalty = 0;
      let collectionTax = 0, collectionInterest = 0, collectionPenalty = 0;

      demand.demandDetails.forEach((detail) => {
        const code = detail.taxHeadMasterCode || "";
        const amount = detail.taxAmount || 0;
        const collected = detail.collectionAmount || 0;

        if (code.includes("INTEREST")) {
          demandInterest += amount;
          collectionInterest += collected;
        } else if (code.includes("PENALTY")) {
          demandPenalty += amount;
          collectionPenalty += collected;
        } else {
          demandTax += amount;
          collectionTax += collected;
        }
      });

      const balanceTax = demandTax - collectionTax;
      const balanceInterest = demandInterest - collectionInterest;
      const balancePenalty = demandPenalty - collectionPenalty;

      totals.demandTax += demandTax;
      totals.demandInterest += demandInterest;
      totals.demandPenalty += demandPenalty;
      totals.collectionTax += collectionTax;
      totals.collectionInterest += collectionInterest;
      totals.collectionPenalty += collectionPenalty;
      totals.balanceTax += balanceTax;
      totals.balanceInterest += balanceInterest;
      totals.balancePenalty += balancePenalty;

      return (
        <tr key={index}>
          <td style={cellStyleLeft}>{period}</td>
          <td style={cellStyleRight}>{demandTax.toFixed(2)}</td>
          <td style={cellStyleRight}>{demandInterest.toFixed(2)}</td>
          <td style={cellStyleRight}>{demandPenalty.toFixed(2)}</td>
          <td style={cellStyleRight}>{collectionTax.toFixed(2)}</td>
          <td style={cellStyleRight}>{collectionInterest.toFixed(2)}</td>
          <td style={cellStyleRight}>{collectionPenalty.toFixed(2)}</td>
          <td style={cellStyleRight}>{balanceTax.toFixed(2)}</td>
          <td style={cellStyleRight}>{balanceInterest.toFixed(2)}</td>
          <td style={cellStyleRight}>{balancePenalty.toFixed(2)}</td>
        </tr>
      );
    });
  };

  const cellStyleRight = { border: "1px solid #ddd", padding: "6px 8px", textAlign: "right" };
  const cellStyleLeft = { border: "1px solid #ddd", padding: "6px 8px", textAlign: "left" };
  const headingConfig = MODAL_HEADING_BY_SERVICE[businessService] || MODAL_HEADING_BY_SERVICE.SW;

  return (
    <Modal
      headerBarMain={
        <Heading label={tr(headingConfig.key, headingConfig.fallback)} />
      }
      headerBarEnd={<CloseBtn onClick={closeModal} />}
      actionCancelLabel={t("CANCEL")}
      actionCancelOnSubmit={closeModal}
      actionSaveLabel={t("PAY")}
      actionSaveOnSubmit={openPayment}
      formId="modal-action"
      popupStyles={{ width: "90%", marginTop: "5px" }}
    >
      {isLoading ? (
        <Loader />
      ) : isError ? (
        <p style={{ color: "red", padding: "1rem" }}>{t("ERROR_LOADING_DATA")}</p>
      ) : (
        <div style={{ overflowX: "auto" }}>
          <table
            style={{
              width: "100%",
              borderCollapse: "collapse",
              fontSize: "14px",
              marginTop: "1rem"
            }}
          >
            <thead>
              <tr style={{ backgroundColor: "#f0f0f0" }}>
                <th rowSpan={2} style={cellStyleLeft}>Installments</th>
                <th colSpan={3} style={{ ...cellStyleRight, textAlign: "center" }}>Demand</th>
                <th colSpan={3} style={{ ...cellStyleRight, textAlign: "center" }}>Collection</th>
                <th colSpan={3} style={{ ...cellStyleRight, textAlign: "center" }}>Balance</th>
              </tr>
              <tr style={{ backgroundColor: "#f9f9f9" }}>
                <th style={cellStyleRight}>Tax</th>
                <th style={cellStyleRight}>Interest</th>
                <th style={cellStyleRight}>Penalty</th>
                <th style={cellStyleRight}>Tax</th>
                <th style={cellStyleRight}>Interest</th>
                <th style={cellStyleRight}>Penalty</th>
                <th style={cellStyleRight}>Tax</th>
                <th style={cellStyleRight}>Interest</th>
                <th style={cellStyleRight}>Penalty</th>
              </tr>
            </thead>
            <tbody>
              {getTableRows()}
              <tr style={{ backgroundColor: "#efefef", fontWeight: "bold" }}>
                <td style={cellStyleLeft}>Total</td>
                <td style={cellStyleRight}>{totals.demandTax.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.demandInterest.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.demandPenalty.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.collectionTax.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.collectionInterest.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.collectionPenalty.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.balanceTax.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.balanceInterest.toFixed(2)}</td>
                <td style={cellStyleRight}>{totals.balancePenalty.toFixed(2)}</td>
              </tr>
            </tbody>
          </table>
        </div>
      )}
    </Modal>
  );
};
