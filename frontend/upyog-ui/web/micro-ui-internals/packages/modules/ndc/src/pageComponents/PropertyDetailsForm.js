import React, { useEffect, useState } from "react";
import { CardLabel, LabelFieldPair, TextInput, Loader, DeleteIcon, Table } from "@nudmcdgnpm/digit-ui-react-components";
import { useForm, Controller } from "react-hook-form";
import { useSelector } from "react-redux";
import { useTranslation } from "react-i18next";
import "../../css/ndc.css";

/**
 * Form step component for viewing, adding, and verifying dues across Water (`WS`), Sewerage (`SW`),
 * and Trade License (`TL`) records associated with the selected property, as well as selecting and
 * validating applicant/owner contact details.
 *
 * State shape (`propertyDetails`, synced to FormComposer via `onSelect("PropertyDetails", ...)`):
 * - `waterConnection`: Array of `{ connectionNo: string, isEdit: boolean, billData: Object, isLoading: boolean }`.
 * - `sewerageConnection`: Array of `{ connectionNo: string, isEdit: boolean, billData: Object, isLoading: boolean }`.
 * - `tradeLicense`: Array of `{ connectionNo: string, billConsumerCode?: string, isEdit: boolean, billData: Object, isLoading: boolean }`.
 * - `tlNumber`: String derived from `tradeLicense[0]?.connectionNo` whenever TL search results sync, a manual TL input changes, or a TL row is deleted.
 * - `propertyBillData`: `{ isLoading: boolean, billData: Object }` for PT bill status.
 * - `firstName`, `email`, `mobileNumber`, `address`, `remarks`: Owner/applicant contact fields.
 *
 * @param {Object} props - Component props.
 * @param {Object} props.config - Form step configuration object.
 * @param {Function} props.onSelect - FormComposer callback `(key, value, config) => void`.
 * @param {string} props.userType - Current portal user type (`"citizen"` or `"employee"`).
 * @param {Object} props.formData - Current NDC form data.
 * @param {Object} props.formState - FormComposer form state.
 * @param {Function} props.clearErrors - Callback to clear validation errors.
 * @returns {JSX.Element} Property details, utility dues, and owner details section.
 */
export const PropertyDetailsForm = ({ config, onSelect, userType, formData, formState, clearErrors }) => {
  const { control, setValue } = useForm({
    mode: "onChange",
  });

  const { t } = useTranslation();

  const apiDataCheck = useSelector((state) => state.ndc.NDCForm?.formData?.responseData);

  const checkApiDataCheck = useSelector((state) => state.ndc.NDCForm?.formData?.apiData);

  const cptFromRedux = useSelector((state) => state.ndc.NDCForm?.formData?.cpt);

  const cpt = cptFromRedux?.details ? cptFromRedux : formData?.cpt?.details ? formData?.cpt : cptFromRedux || formData?.cpt;

  const tenantId =
    cpt?.details?.tenantId ||
    Digit.ULBService.getCitizenCurrentTenant(true) ||
    Digit.ULBService.getCurrentTenantId();

  const getFieldLabel = (key, fallback) => {
    const translated = t(key);
    return translated && translated !== key ? translated : fallback;
  };

  const propertyId = cpt?.details?.propertyId;
  const ownerMobile =
    cpt?.details?.owners?.find((o) => o.status !== "INACTIVE" && o.mobileNumber)?.mobileNumber ||
    cpt?.details?.owners?.[0]?.mobileNumber ||
    "";

  const [showToast, setShowToast] = useState(null);
  const [propertyLoader, setPropertyLoader] = useState(false);
  const [showPayModal, setShowPayModal] = useState(false);
  const [selectedBillData, setSelectedBillData] = useState({});
  const [propertyDetails, setPropertyDetails] = useState(formData?.PropertyDetails || {});
  const [selectedRow, setSelectedRow] = useState(null);

  const { isLoading: waterConnectionLoading, data: waterConnectionData } = Digit.Hooks.ws.useSearchWS({
    tenantId,
    filters: {
      searchType: "CONNECTION",
      propertyId: propertyId,
    },
    config: {
      enabled: Boolean(propertyId && tenantId),
    },
    bussinessService: "WS",
    t,
  });

  const { isLoading: waterApplicationLoading, data: waterApplicationData } = Digit.Hooks.ws.useSearchWS({
    tenantId,
    filters: {
      searchType: "APPLICATION",
      propertyId: propertyId,
    },
    config: {
      enabled: Boolean(propertyId && tenantId),
    },
    bussinessService: "WS",
    t,
  });

  const { isLoading: sewerageConnectionLoading, data: sewerageConnectionData } = Digit.Hooks.ws.useSearchWS({
    tenantId,
    filters: {
      searchType: "CONNECTION",
      propertyId: propertyId,
    },
    config: {
      enabled: Boolean(propertyId && tenantId),
    },
    bussinessService: "SW",
    t,
  });

  const { isLoading: sewerageApplicationLoading, data: sewerageApplicationData } = Digit.Hooks.ws.useSearchWS({
    tenantId,
    filters: {
      searchType: "APPLICATION",
      propertyId: propertyId,
    },
    config: {
      enabled: Boolean(propertyId && tenantId),
    },
    bussinessService: "SW",
    t,
  });

  const { isLoading: tradeLicenseLoading, data: tradeLicenseData } = Digit.Hooks.tl.useSearch({
    tenantId,
    filters: {
      mobileNumber: ownerMobile,
      limit: 50,
    },
    config: {
      enabled: Boolean(propertyId && tenantId && ownerMobile),
    },
  });

  /*
   * Inline styles are kept here so the owner section remains
   * exactly aligned with the reference UI without changing
   * any form functionality.
   */
  const ownerFieldStyle = {
    display: "flex",
    flexDirection: "column",
    alignItems: "flex-start",
    justifyContent: "flex-start",
    width: "100%",
    margin: "18px 0 16px 0",
    padding: 0,
    boxSizing: "border-box",
  };

  const ownerLabelStyle = {
    display: "block",
    width: "100%",
    margin: "0 0 6px 0",
    padding: 0,
    textAlign: "left",
    fontSize: "10px",
    fontWeight: 700,
    lineHeight: "14px",
    boxSizing: "border-box",
  };

  const ownerFieldContainerStyle = {
    width: "300px",
    minWidth: "300px",
    maxWidth: "300px",
    margin: 0,
    padding: 0,
    boxSizing: "border-box",
  };

  const ownerInputStyle = {
    width: "300px",
    minWidth: "300px",
    maxWidth: "300px",
    height: "26px",
    minHeight: "26px",
    padding: "3px 8px",
    fontSize: "12px",
    lineHeight: "18px",
    boxSizing: "border-box",
  };

  const ownerTableStyle = {
    width: "372px",
    minWidth: "372px",
    maxWidth: "372px",
  };

  const citizenOwnerFieldStyle = {
    display: "flex",
    flexDirection: "column",
    alignItems: "stretch",
    justifyContent: "flex-start",
    width: "100%",
    margin: 0,
    padding: 0,
    boxSizing: "border-box",
  };

  const citizenOwnerLabelStyle = {
    display: "block",
    width: "100%",
    margin: "0 0 8px 0",
    padding: 0,
    textAlign: "left",
    fontSize: "13.5px",
    fontWeight: 600,
    lineHeight: "1.4",
    color: "#1e293b",
    boxSizing: "border-box",
  };

  const citizenOwnerFieldContainerStyle = {
    width: "100%",
    minWidth: 0,
    maxWidth: "100%",
    margin: 0,
    padding: 0,
    boxSizing: "border-box",
  };

  const citizenOwnerInputStyle = {
    width: "100%",
    minWidth: 0,
    maxWidth: "100%",
    boxSizing: "border-box",
  };

  const applicationFeeColumns = [
    {
      Header: t("TL_COMMON_TABLE_COL_OWN_NAME"),
      accessor: "name",
      Cell: ({ row }) => <div>{row?.original?.name}</div>,
    },
    {
      Header: "",
      accessor: "amount",
      Cell: ({ row }) => (
        <input
          type="radio"
          name="applicationFee"
          checked={selectedRow?.uuid === row?.original?.uuid}
          onChange={() => setSelectedRow(row?.original)}
        />
      ),
    },
  ];

  useEffect(() => {
    const owner = cpt?.details?.owners?.[0];
    const ownerObj = selectedRow;
    const emailApi = apiDataCheck?.[0]?.owners?.[0]?.emailId;

    const firstName = ownerObj?.name || owner?.name || "";
    const emailFromOwner = ownerObj?.emailId || emailApi || owner?.emailId || "";
    const mobileNumber = ownerObj?.mobileNumber || owner?.mobileNumber || "";
    const address = ownerObj?.permanentAddress || owner?.permanentAddress || "";

    if (firstName) setValue("firstName", firstName);
    if (mobileNumber) setValue("mobileNumber", mobileNumber);
    if (address) setValue("address", address);
    if (emailFromOwner) setValue("email", emailFromOwner);

    setPropertyDetails((prev) => {
      const updated = { ...prev };
      if (firstName) updated.firstName = firstName;
      if (mobileNumber) updated.mobileNumber = mobileNumber;
      if (address) updated.address = address;

      // Only set email from owner/api if user hasn't already entered an email
      if (emailFromOwner && !prev?.email) {
        updated.email = emailFromOwner;
      }

      if (!updated.propertyBillData) {
        updated.propertyBillData = {
          isLoading: false,
          billData: prev?.propertyBillData?.billData || {},
        };
      }

      return updated;
    });
  }, [cpt?.details, apiDataCheck, selectedRow]);

  /**
   * Merges issued WS/SW connections with pending-payment applications (`PENDING_FOR_PAYMENT`),
   * deduplicating by connection/application number.
   *
   * @param {Array<Object>} connectionsData - Issued connection records (`connectionNo`).
   * @param {Array<Object>} applicationsData - Application records (`applicationNo`, `applicationStatus`).
   * @returns {Array<{connectionNo: string, isEdit: boolean, billData: Object, isLoading: boolean}>} Normalized row list.
   */
  const mergeWsSwRows = (connectionsData, applicationsData) => {
    const seen = new Set();
    const rows = [];

    (connectionsData || []).forEach((item) => {
      const code = item?.connectionNo;
      if (code && !seen.has(code)) {
        seen.add(code);
        rows.push({
          connectionNo: code,
          isEdit: false,
          billData: {},
          isLoading: false,
        });
      }
    });

    (applicationsData || []).forEach((item) => {
      const code = item?.applicationNo;
      if (code && !seen.has(code) && (!item?.connectionNo || item?.applicationStatus === "PENDING_FOR_PAYMENT")) {
        seen.add(code);
        rows.push({
          connectionNo: code,
          isEdit: false,
          billData: {},
          isLoading: false,
        });
      }
    });

    return rows;
  };

  useEffect(() => {
    let waterConnection = [];

    if (apiDataCheck?.[0]?.NdcDetails) {
      waterConnection =
        apiDataCheck?.[0]?.NdcDetails?.filter(
          (item) => item.businessService === "WS" || item.businessService === "WS.ONE_TIME_FEE"
        )?.map((item) => ({
          connectionNo: item?.consumerCode,
          isEdit: false,
          billData: {
            totalAmount: 0,
          },
          isLoading: false,
        })) || [];
    } else {
      waterConnection = mergeWsSwRows(waterConnectionData, waterApplicationData);
    }

    setPropertyDetails((prev) => {
      const manualRows = (prev?.waterConnection || []).filter((item) => item?.isEdit);
      return {
        ...prev,
        waterConnection: [...waterConnection, ...manualRows],
      };
    });
  }, [waterConnectionData, waterApplicationData, apiDataCheck]);

  useEffect(() => {
    let sewerageConnection = [];

    if (apiDataCheck?.[0]?.NdcDetails) {
      sewerageConnection =
        apiDataCheck?.[0]?.NdcDetails?.filter(
          (item) => item.businessService === "SW" || item.businessService === "SW.ONE_TIME_FEE"
        )?.map((item) => ({
          connectionNo: item?.consumerCode,
          isEdit: false,
          billData: {
            totalAmount: 0,
          },
          isLoading: false,
        })) || [];
    } else {
      sewerageConnection = mergeWsSwRows(sewerageConnectionData, sewerageApplicationData);
    }

    setPropertyDetails((prev) => {
      const manualRows = (prev?.sewerageConnection || []).filter((item) => item?.isEdit);
      return {
        ...prev,
        sewerageConnection: [...sewerageConnection, ...manualRows],
      };
    });
  }, [sewerageConnectionData, sewerageApplicationData, apiDataCheck]);

  useEffect(() => {
    let tradeLicense = [];

    if (apiDataCheck?.[0]?.NdcDetails) {
      tradeLicense =
        apiDataCheck?.[0]?.NdcDetails?.filter((item) => item.businessService === "TL")?.map((item) => ({
          connectionNo: item?.consumerCode,
          isEdit: false,
          billData: {
            totalAmount: item?.dueAmount !== undefined ? item?.dueAmount : 0,
            status: item?.status,
          },
          isLoading: false,
        })) || [];
    } else {
      const rawLicenses = Array.isArray(tradeLicenseData?.Licenses)
        ? tradeLicenseData.Licenses
        : Array.isArray(tradeLicenseData)
        ? tradeLicenseData
        : [];

      const RELEVANT_TL_STATUSES = new Set(["APPROVED", "EXPIRED", "MANUALEXPIRED", "PENDINGPAYMENT"]);

      const filteredLicenses = rawLicenses.filter((lic) => {
        if (!propertyId) return false;
        const hasIssuedLicense = Boolean(lic?.licenseNumber);
        const isPendingPayment = lic?.status === "PENDINGPAYMENT";
        if (!hasIssuedLicense && !isPendingPayment) return false;
        if (lic?.status && !RELEVANT_TL_STATUSES.has(lic.status) && !hasIssuedLicense) return false;

        let addDetail = lic?.tradeLicenseDetail?.additionalDetail || lic?.additionalDetail;
        if (typeof addDetail === "string") {
          try {
            addDetail = JSON.parse(addDetail);
          } catch (e) {
            addDetail = null;
          }
        }
        const licPropId =
          addDetail?.propertyId ||
          addDetail?.cptId?.id ||
          lic?.tradeLicenseDetail?.cptId ||
          lic?.propertyId;

        return (
          typeof licPropId === "string" &&
          licPropId.trim().toLowerCase() === propertyId.trim().toLowerCase()
        );
      });

      tradeLicense =
        filteredLicenses
          ?.map((item) => ({
            connectionNo: item?.licenseNumber || item?.applicationNumber || "",
            billConsumerCode: item?.applicationNumber || item?.licenseNumber || "",
            isEdit: false,
            billData: {},
            isLoading: false,
          }))
          ?.filter((item) => !!item.connectionNo) || [];
    }

    setPropertyDetails((prev) => {
      const manualRows = (prev?.tradeLicense || []).filter((item) => item?.isEdit);
      const combined = [...tradeLicense, ...manualRows];

      return {
        ...prev,
        tradeLicense: combined,
        tlNumber: combined?.[0]?.connectionNo || "",
      };
    });
  }, [tradeLicenseData, apiDataCheck, propertyId]);

  useEffect(() => {
    if (typeof onSelect === "function") {
      onSelect("PropertyDetails", propertyDetails, config);
    }
  }, [propertyDetails]);

  /**
   * Appends an empty editable row to `propertyDetails.waterConnection`.
   *
   * @returns {void}
   */
  function addWaterConnection() {
    setPropertyDetails((prev) => ({
      ...prev,
      waterConnection: [
        ...(prev.waterConnection || []),
        {
          connectionNo: "",
          isEdit: true,
          billData: {},
          isLoading: false,
        },
      ],
    }));
  }

  /**
   * Appends an empty editable row to `propertyDetails.sewerageConnection`.
   *
   * @returns {void}
   */
  function addSewerageConnection() {
    setPropertyDetails((prev) => ({
      ...prev,
      sewerageConnection: [
        ...(prev.sewerageConnection || []),
        {
          connectionNo: "",
          isEdit: true,
          billData: {},
          isLoading: false,
        },
      ],
    }));
  }

  /**
   * Appends an empty editable Trade License entry to `propertyDetails.tradeLicense`.
   *
   * Row state shape: `{ connectionNo: string, isEdit: boolean, billData: Object, isLoading: boolean }`.
   * Note: `propertyDetails.tlNumber` is derived from `tradeLicense[0]?.connectionNo` and is updated
   * automatically when TL search results sync, when the first TL input value changes, or when a TL row is deleted.
   *
   * @returns {void}
   */
  function addTradeLicense() {
    setPropertyDetails((prev) => ({
      ...prev,
      tradeLicense: [
        ...(prev.tradeLicense || []),
        {
          connectionNo: "",
          isEdit: true,
          billData: {},
          isLoading: false,
        },
      ],
    }));
  }

  const SERVICE_LIST_KEY = {
    WS: "waterConnection",
    SW: "sewerageConnection",
    TL: "tradeLicense",
  };

  const getNoBillMessage = (service) => {
    if (service === "WS") return t("NDC_NO_BILLS_FOUND_WS");
    if (service === "SW") return t("NDC_NO_BILLS_FOUND_SW");
    if (service === "TL") {
      return t("NDC_NO_BILLS_FOUND_TL") !== "NDC_NO_BILLS_FOUND_TL"
        ? t("NDC_NO_BILLS_FOUND_TL")
        : "No dues found for Trade License";
    }
    return t("NDC_NO_BILLS_FOUND_PROPERTY");
  };

  /**
   * Functionally updates a single row at `index` inside `propertyDetails[SERVICE_LIST_KEY[service]]`
   * using `prev` so concurrent bill checks do not overwrite each other.
   *
   * @param {"WS"|"SW"|"TL"} service - Service code mapping to the connection/license list key.
   * @param {number} index - Zero-based row index to update.
   * @param {Object} patch - Partial row fields to merge (e.g., `{ billData, isLoading }`).
   * @returns {void}
   */
  const updateServiceItem = (service, index, patch) => {
    const listKey = SERVICE_LIST_KEY[service];
    if (!listKey) return;

    setPropertyDetails((prev) => {
      const list = [...(prev?.[listKey] || [])];
      if (!list[index]) return prev;
      list[index] = {
        ...list[index],
        ...patch,
      };
      return {
        ...prev,
        [listKey]: list,
      };
    });
  };

  /**
   * Fetches billing dues for a Property (`PT`), Water (`WS`/`WS.ONE_TIME_FEE`), Sewerage (`SW`/`SW.ONE_TIME_FEE`),
   * or Trade License (`TL`) consumer code and updates the corresponding row or `propertyBillData` state.
   *
   * Behavior by service:
   * - `WS` / `SW`: Checks `WS.ONE_TIME_FEE` / `SW.ONE_TIME_FEE` for `WS_AP`/`SW_AP` application numbers
   *   (or as a fallback when no regular connection bill exists).
   * - `TL`: Queries `fetchBill` with `businessService: "TL"` and `consumercodes`. If no bill is returned
   *   (e.g., a manually entered `licenseNumber`), resolves `applicationNumber` via `Digit.TLService.TLsearch`
   *   and retries `fetchBill`.
   * - `PT`: Updates `propertyDetails.propertyBillData` (`{ isLoading, billData }`) and toggles `propertyLoader`.
   *
   * @param {"PT"|"WS"|"SW"|"TL"} bussinessService - Service identifier for the bill lookup.
   * @param {string} consumercodes - Consumer code (`propertyId`, `connectionNo`/`applicationNo`, or TL `applicationNumber`/`licenseNumber`).
   * @param {number} [index] - Row index within `waterConnection`, `sewerageConnection`, or `tradeLicense` (unused for `PT`).
   * @returns {Promise<void>}
   */
  async function fetchBill(bussinessService, consumercodes, index) {
    try {
      const listKey = SERVICE_LIST_KEY[bussinessService];
      if (listKey) {
        if (!propertyDetails?.[listKey]?.[index]) {
          return;
        }
        updateServiceItem(bussinessService, index, { isLoading: true });
      } else if (bussinessService === "PT") {
        setPropertyLoader(true);
      }

      let result = null;
      const trimmedCode = String(consumercodes || "").trim();
      const servicesToCheck =
        bussinessService === "WS"
          ? trimmedCode.startsWith("WS_AP")
            ? ["WS.ONE_TIME_FEE", "WS"]
            : ["WS", "WS.ONE_TIME_FEE"]
          : bussinessService === "SW"
          ? trimmedCode.startsWith("SW_AP")
            ? ["SW.ONE_TIME_FEE", "SW"]
            : ["SW", "SW.ONE_TIME_FEE"]
          : [bussinessService];

      for (const svc of servicesToCheck) {
        const res = await Digit.PaymentService.fetchBill(tenantId, {
          businessService: svc,
          consumerCode: trimmedCode,
        });
        result = res;
        if (res?.Bill?.length > 0) {
          break;
        }
      }

      // If checking TL with a manually entered licenseNumber returns no bill, resolve its applicationNumber
      if (bussinessService === "TL" && !(result?.Bill?.length > 0) && trimmedCode) {
        try {
          const tlRes = await Digit.TLService.TLsearch({
            tenantId,
            filters: { licenseNumbers: trimmedCode },
          });
          const appNo = tlRes?.Licenses?.[0]?.applicationNumber;
          if (appNo && appNo !== trimmedCode) {
            result = await Digit.PaymentService.fetchBill(tenantId, {
              businessService: "TL",
              consumerCode: appNo,
            });
          }
        } catch (tlErr) {
          console.error("Error resolving TL applicationNumber for bill lookup:", tlErr);
        }
      }

      if (result?.Bill?.length > 0) {
        const bill = result.Bill[0];

        if (listKey) {
          updateServiceItem(bussinessService, index, { billData: bill, isLoading: false });
        } else if (bussinessService === "PT") {
          setPropertyDetails((prev) => ({
            ...prev,
            propertyBillData: {
              ...(prev.propertyBillData || {}),
              billData: bill,
              isLoading: false,
            },
          }));
          setPropertyLoader(false);
        }

        setShowToast(
          Number(bill?.totalAmount) > 0
            ? { error: true, label: t("NDC_MESSAGE_DUES_FOUND_PLEASE_PAY") }
            : { error: false, label: getNoBillMessage(bussinessService) }
        );
        return;
      }

      if (listKey) {
        updateServiceItem(bussinessService, index, { billData: { totalAmount: 0 }, isLoading: false });
      } else if (bussinessService === "PT") {
        setPropertyDetails((prev) => ({
          ...prev,
          propertyBillData: {
            ...(prev.propertyBillData || {}),
            isLoading: false,
            billData: { totalAmount: 0 },
          },
        }));
        setPropertyLoader(false);
      }

      setShowToast({
        error: false,
        label: getNoBillMessage(bussinessService),
      });
    } catch (error) {
      console.error("Error while fetching bill:", error);

      setPropertyLoader(false);
      updateServiceItem(bussinessService, index, { isLoading: false });

      setShowToast({
        error: true,
        label: t("NDC_MESSAGE_FETCH_FAILED"),
      });
    }
  }

  const PayWSBillModal = Digit?.ComponentRegistryService?.getComponent("PayWSBillModal");

  useEffect(() => {
    if (!showToast) {
      return;
    }

    const timer = setTimeout(() => {
      setShowToast(null);
    }, 3000);

    return () => clearTimeout(timer);
  }, [showToast]);

  useEffect(() => {
    if (!selectedRow && checkApiDataCheck?.Applications?.[0]) {
      const owners = checkApiDataCheck?.Applications?.[0]?.owners;

      const primaryOwner = owners?.find((owner) => owner?.isPrimaryOwner);

      if (primaryOwner) {
        setSelectedRow(primaryOwner);
      }
    } else if (!selectedRow && cpt?.details?.owners?.length > 0) {
      setSelectedRow(cpt.details.owners[0]);
    }
  }, [checkApiDataCheck, cpt?.details?.owners, selectedRow]);

  const isCitizen = window.location.href.includes("/citizen");

  const renderConnectionRows = (connectionType, connections, loading, labelKey, checkStatusKey, addHandler) => {
    const serviceCode = connectionType === "waterConnection" ? "WS" : connectionType === "tradeLicense" ? "TL" : "SW";
    const sectionClass =
      connectionType === "waterConnection"
        ? "ndc-waterConnection-section"
        : connectionType === "tradeLicense"
        ? "ndc-tradeLicense-section"
        : "ndc-sewerage-section";
    const addClass =
      connectionType === "waterConnection"
        ? "ndc-add-connection"
        : connectionType === "tradeLicense"
        ? "ndc-add-tradeLicense"
        : "ndc-add-sewerage";
    const addButtonLabel =
      connectionType === "waterConnection"
        ? t("ADD_WATER")
        : connectionType === "tradeLicense"
        ? (t("ADD_TRADE_LICENSE") && t("ADD_TRADE_LICENSE") !== "ADD_TRADE_LICENSE" ? t("ADD_TRADE_LICENSE") : "Add Trade License")
        : t("ADD_SEWERAGE");
    const displayLabel =
      labelKey === "NDC_TRADE_LICENSE"
        ? (t("NDC_TRADE_LICENSE") && t("NDC_TRADE_LICENSE") !== "NDC_TRADE_LICENSE"
            ? t("NDC_TRADE_LICENSE")
            : (t("TL_TRADE_LICENSE") && t("TL_TRADE_LICENSE") !== "TL_TRADE_LICENSE"
                ? t("TL_TRADE_LICENSE")
                : "Trade License"))
        : t(labelKey);
    const displayCheckStatus =
      checkStatusKey === "CHECK_STATUS_TRADE_LICENSE"
        ? (t("CHECK_STATUS_TRADE_LICENSE") && t("CHECK_STATUS_TRADE_LICENSE") !== "CHECK_STATUS_TRADE_LICENSE"
            ? t("CHECK_STATUS_TRADE_LICENSE")
            : (t("CHECK_STATUS") && t("CHECK_STATUS") !== "CHECK_STATUS" ? t("CHECK_STATUS") : "Check Status"))
        : t(checkStatusKey);

    return (
      <div className={`ndc-connection-section ${sectionClass}`}>
        <div className="ndc-field-label-wrapper">
          <CardLabel className="card-label-smaller ndc_card_labels">{displayLabel}</CardLabel>
        </div>

        {loading ? (
          <Loader />
        ) : (
          <div className="ndc-connection-list">
            {connections?.map((item, index) => (
              <div key={index} className="ndc-connection-row">
                <Controller
                  control={control}
                  name={`${connectionType}[${index}]`}
                  defaultValue={item?.connectionNo || ""}
                  render={({ field }) => (
                    <TextInput
                      value={item?.connectionNo || ""}
                      onChange={(e) => {
                        const value = e.target.value;

                        const updated = [...(connections || [])];

                        updated[index] = {
                          ...updated[index],
                          connectionNo: value,
                          billConsumerCode: value,
                          billData: {},
                        };

                        setPropertyDetails((prev) => ({
                          ...prev,
                          [connectionType]: updated,
                          ...(connectionType === "tradeLicense" ? { tlNumber: updated?.[0]?.connectionNo || "" } : {}),
                        }));

                        field.onChange(value);
                      }}
                      onBlur={field.onBlur}
                      disabled={!item?.isEdit}
                      className="ndc-input"
                    />
                  )}
                />

                {item?.isLoading ? (
                  <Loader />
                ) : (
                  <div className="ndc-action-column">
                    {!apiDataCheck?.[0]?.NdcDetails && item?.connectionNo && !item?.billData?.id && item?.billData?.totalAmount !== 0 && (
                      <button
                        type="button"
                        className="submit-bar ndc-action-button"
                        onClick={() => fetchBill(serviceCode, item.billConsumerCode || item.connectionNo, index)}
                      >
                        {displayCheckStatus}
                      </button>
                    )}

                    {item?.connectionNo && item?.billData?.totalAmount > 0 && (
                      <button
                        type="button"
                        className="submit-bar ndc-action-button"
                        onClick={() => {
                          setSelectedBillData(item?.billData);
                          setShowPayModal(true);
                        }}
                      >
                        {t("PAY_DUES")}
                      </button>
                    )}

                    {item?.connectionNo && item?.billData?.totalAmount === 0 && <div className="ndc-no-dues-box">{t("NO_DUES")}</div>}

                    {item?.isEdit && (
                      <button
                        type="button"
                        className="ndc-delete-button"
                        onClick={() => {
                          const updated = [...(connections || [])];

                          updated.splice(index, 1);

                          setPropertyDetails((prev) => ({
                            ...prev,
                            [connectionType]: updated,
                            ...(connectionType === "tradeLicense" ? { tlNumber: updated?.[0]?.connectionNo || "" } : {}),
                          }));
                        }}
                      >
                        <DeleteIcon className="delete" fill="#a82227" />
                      </button>
                    )}
                  </div>
                )}
              </div>
            ))}
          </div>
        )}

        <div className={`ndc-add-connection ${addClass}`}>
          <button type="button" className="submit-bar ndc-action-button" onClick={addHandler}>
            {addButtonLabel}
          </button>
        </div>
      </div>
    );
  };

  return (
    <div className="ndc-margin-bottom-16 ndc-form-root">
      <div className="ndc-details-form-wrapper">
        {(cpt?.details || apiDataCheck?.[0]?.NdcDetails) && (
          <div>
            {renderConnectionRows(
              "waterConnection",
              propertyDetails?.waterConnection,
              waterConnectionLoading || waterApplicationLoading,
              "NDC_WATER_CONNECTION",
              "CHECK_STATUS_WATER",
              addWaterConnection,
            )}

            {renderConnectionRows(
              "sewerageConnection",
              propertyDetails?.sewerageConnection,
              sewerageConnectionLoading || sewerageApplicationLoading,
              "NDC_SEWERAGE_CONNECTION",
              "CHECK_STATUS_SEWERAGE",
              addSewerageConnection,
            )}

            {renderConnectionRows(
              "tradeLicense",
              propertyDetails?.tradeLicense,
              tradeLicenseLoading,
              "NDC_TRADE_LICENSE",
              "CHECK_STATUS_TRADE_LICENSE",
              addTradeLicense,
            )}

            <div className="ndc-owner-selection">
              <p className="ndc-owner-help">{t("NDC_OWNER_ACCESS_MESSAGE")}</p>

              <div className="ndc-owner-table" style={isCitizen ? undefined : ownerTableStyle}>
                <Table
                  className="customTable table-border-style"
                  t={t}
                  data={cpt?.details?.owners || []}
                  columns={applicationFeeColumns}
                  getCellProps={() => ({})}
                  disableSort={true}
                  manualPagination={false}
                  isPaginationRequired={false}
                />
              </div>
            </div>

            {selectedRow && (
              <div className="citizen-ndc-owner-grid">
                {/* FULL NAME */}
                <div className="ndc-owner-field ndc-owner-field-first" style={isCitizen ? citizenOwnerFieldStyle : ownerFieldStyle}>
                  <CardLabel className="card-label-smaller ndc_card_labels" style={isCitizen ? citizenOwnerLabelStyle : ownerLabelStyle}>
                    {getFieldLabel("NDC_FULL_NAME", "Full Name")}
                    <span className="ndc-required-star"> *</span>
                  </CardLabel>

                  <div className="form-field ndc-field-container" style={isCitizen ? citizenOwnerFieldContainerStyle : ownerFieldContainerStyle}>
                    <Controller
                      control={control}
                      name="firstName"
                      defaultValue={propertyDetails?.firstName || ""}
                      rules={{
                        required: t("REQUIRED_FIELD"),
                        validate: {
                          pattern: (value) => {
                            if (!value || String(value).trim() === "") {
                              return t("REQUIRED_FIELD");
                            }

                            return /^[-@.\/#&+\w\s]*$/.test(String(value)) ? true : t("INVALID_NAME");
                          },
                        },
                      }}
                      render={({ field }) => (
                        <TextInput
                          value={propertyDetails?.firstName || ""}
                          onChange={(e) => {
                            const value = e.target.value;

                            setPropertyDetails((prev) => ({
                              ...prev,
                              firstName: value,
                            }));

                            field.onChange(value);
                          }}
                          onBlur={field.onBlur}
                          disabled={!!cpt?.details?.owners?.[0]?.name}
                          className="ndc-input"
                          style={isCitizen ? citizenOwnerInputStyle : ownerInputStyle}
                        />
                      )}
                    />
                  </div>
                </div>

                {/* EMAIL */}
                <div className="ndc-owner-field" style={isCitizen ? citizenOwnerFieldStyle : ownerFieldStyle}>
                  <CardLabel className="card-label-smaller ndc_card_labels" style={isCitizen ? citizenOwnerLabelStyle : ownerLabelStyle}>
                    {getFieldLabel("NDC_EMAIL", "Email")}
                    <span className="ndc-required-star"> *</span>
                  </CardLabel>

                  <div className="form-field ndc-field-container" style={isCitizen ? citizenOwnerFieldContainerStyle : ownerFieldContainerStyle}>
                    <Controller
                      control={control}
                      name="email"
                      defaultValue={propertyDetails?.email || ""}
                      rules={{
                        required: t("REQUIRED_FIELD"),
                        validate: {
                          pattern: (value) => {
                            if (!value || String(value).trim() === "") {
                              return t("REQUIRED_FIELD");
                            }

                            return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(value).trim()) ? true : t("INVALID_EMAIL");
                          },
                        },
                      }}
                      render={({ field }) => (
                        <TextInput
                          name="email"
                          type="email"
                          value={propertyDetails?.email || ""}
                          onChange={(e) => {
                            const value = e.target.value;

                            setPropertyDetails((prev) => ({
                              ...prev,
                              email: value,
                            }));

                            field.onChange(value);
                          }}
                          onBlur={field.onBlur}
                          className="ndc-input"
                          style={isCitizen ? citizenOwnerInputStyle : ownerInputStyle}
                        />
                      )}
                    />
                  </div>
                </div>

                {/* MOBILE NUMBER */}
                <div className="ndc-owner-field" style={isCitizen ? citizenOwnerFieldStyle : ownerFieldStyle}>
                  <CardLabel className="card-label-smaller ndc_card_labels" style={isCitizen ? citizenOwnerLabelStyle : ownerLabelStyle}>
                    {getFieldLabel("NDC_MOBILE_NUMBER", "Mobile Number")}
                    <span className="ndc-required-star"> *</span>
                  </CardLabel>

                  <div className="form-field ndc-field-container" style={isCitizen ? citizenOwnerFieldContainerStyle : ownerFieldContainerStyle}>
                    <Controller
                      control={control}
                      name="mobileNumber"
                      defaultValue={propertyDetails?.mobileNumber || ""}
                      rules={{
                        required: t("REQUIRED_FIELD"),
                        validate: {
                          pattern: (value) => {
                            const mobile = String(value || "").trim();

                            if (!mobile) {
                              return t("REQUIRED_FIELD");
                            }

                            return /^[6-9]\d{9}$/.test(mobile) ? true : t("NDC_MESSAGE_MOBILE_NUMBER_MUST_BE_A_VALID_TEN_DIGIT_INDIAN_NUMBER");
                          },
                        },
                      }}
                      render={({ field }) => (
                        <TextInput
                          value={propertyDetails?.mobileNumber || ""}
                          onChange={(e) => {
                            const value = e.target.value;

                            setPropertyDetails((prev) => ({
                              ...prev,
                              mobileNumber: value,
                            }));

                            field.onChange(value);
                          }}
                          onBlur={field.onBlur}
                          disabled={!!cpt?.details?.owners?.[0]?.mobileNumber}
                          className="ndc-input"
                          style={isCitizen ? citizenOwnerInputStyle : ownerInputStyle}
                        />
                      )}
                    />
                  </div>
                </div>

                {/* ADDRESS */}
                <div className="ndc-owner-field" style={isCitizen ? citizenOwnerFieldStyle : ownerFieldStyle}>
                  <CardLabel className="card-label-smaller ndc_card_labels" style={isCitizen ? citizenOwnerLabelStyle : ownerLabelStyle}>
                    {getFieldLabel("NDC_ADDRESS", "Address")}
                    <span className="ndc-required-star"> *</span>
                  </CardLabel>

                  <div className="form-field ndc-field-container" style={isCitizen ? citizenOwnerFieldContainerStyle : ownerFieldContainerStyle}>
                    <Controller
                      control={control}
                      name="address"
                      defaultValue={propertyDetails?.address || ""}
                      rules={{
                        required: t("REQUIRED_FIELD"),
                        validate: {
                          required: (value) => (value && String(value).trim() !== "" ? true : t("REQUIRED_FIELD")),
                        },
                      }}
                      render={({ field }) => (
                        <TextInput
                          value={propertyDetails?.address || ""}
                          onChange={(e) => {
                            const value = e.target.value;

                            setPropertyDetails((prev) => ({
                              ...prev,
                              address: value,
                            }));

                            field.onChange(value);
                          }}
                          onBlur={field.onBlur}
                          disabled={!!cpt?.details?.owners?.[0]?.permanentAddress}
                          className="ndc-input"
                          style={isCitizen ? citizenOwnerInputStyle : ownerInputStyle}
                        />
                      )}
                    />
                  </div>
                </div>
              </div>
            )}
          </div>
        )}

        <div className="citizen-ndc-extra-grid">
          {/* REMARKS */}
          <div className="ndc-owner-field ndc-owner-field-remarks" style={isCitizen ? citizenOwnerFieldStyle : ownerFieldStyle}>
            <CardLabel className="card-label-smaller ndc_card_labels" style={isCitizen ? citizenOwnerLabelStyle : ownerLabelStyle}>
              {getFieldLabel("Remarks", "Remarks")}
            </CardLabel>

            <div className="form-field ndc-field-container" style={isCitizen ? citizenOwnerFieldContainerStyle : ownerFieldContainerStyle}>
              <Controller
                control={control}
                name="remarks"
                defaultValue={propertyDetails?.remarks || ""}
                rules={{
                  required: t("REQUIRED_FIELD"),
                }}
                render={({ field }) => (
                  <TextInput
                    value={propertyDetails?.remarks || ""}
                    onChange={(e) => {
                      const value = e.target.value;

                      setPropertyDetails((prev) => ({
                        ...prev,
                        remarks: value,
                      }));

                      field.onChange(value);
                    }}
                    onBlur={field.onBlur}
                    className="ndc-input"
                    style={isCitizen ? citizenOwnerInputStyle : ownerInputStyle}
                  />
                )}
              />
            </div>
          </div>
        </div>

        {showToast && (
          <div className="ndc-details-form-message" role="alert">
            {t(showToast?.label)}
          </div>
        )}

        {showPayModal && PayWSBillModal && (
          <PayWSBillModal
            setShowToast={() => {
              setShowPayModal(false);
              setSelectedBillData({});
            }}
            billData={{
              ...selectedBillData,
              propertyId: propertyId || cpt?.details?.propertyId || formData?.cpt?.details?.propertyId || "",
            }}
          />
        )}

        {propertyLoader && <Loader />}
      </div>
    </div>
  );
};

export default PropertyDetailsForm;
