import "../../css/ndc.css";
import React, { useState, useEffect, useRef, useMemo } from "react";
import { Dropdown, RadioButtons, Localities, TextInput, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import { useDispatch, useSelector } from "react-redux";
import { updateNDCForm } from "../redux/actions/NDCFormActions";
import { useLocation, Link } from "react-router-dom";
import { Loader } from "../components/Loader";
import { formatPropertyAddress as getAddress } from "../utils";

/**
 * Masks a mobile number so only the last 4 digits remain visible (e.g. `******1234`).
 *
 * @param {string|number} mobile - Raw mobile number.
 * @returns {string} Masked mobile number, or empty string when absent.
 */
const maskMobileNumber = (mobile) => {
  if (!mobile) return "";
  const str = String(mobile).trim();
  if (str.length <= 4) return str;
  return "******" + str.slice(-4);
};

/**
 * Generic property search, selection, and Property Tax dues verification component for the NDC flow.
 *
 * Supports two search modes:
 * - Mode `"0"` (`PT_KNOW_PTID`): Search by Owner's Mobile Number, Property ID, or Old Property ID.
 * - Mode `"1"` (`PT_SEARCH_DOOR_NO`): Search by Locality, Door Number, or Owner's Name.
 *
 * Side effects:
 * - Calls `onSelect(config.key, ...)` and dispatches `updateNDCForm(config.key, ...)` to sync selected property and dues into Redux.
 * - Calls `onSelect("PropertyDetails", ...)` to populate or reset `PropertyDetails` (owner contact details, `propertyBillData`, and `waterConnection`, `sewerageConnection`, `tradeLicense` arrays).
 * - In the citizen flow, restricts search results to the logged-in user's properties (scoping non-`propertyIds` server queries with `mobileNumber`) and masks owner mobile numbers in search results.
 * - Requires explicit City dropdown selection before searching on a new application; restores saved city/property when returning from payment redirection or editing an existing application.
 * - Reads and consumes the user-scoped `NDC_LAST_PROPERTY_ID_<uuid>` session key when pre-filling from payment redirection (skipping storage access when `uuid` is absent).
 *
 * @param {Object} props - Component props.
 * @param {Object} props.config - Form step configuration containing `config.key` (e.g., `"cpt"`).
 * @param {Function} props.onSelect - FormComposer callback `(key, value) => void` used to update `config.key` and `"PropertyDetails"`.
 * @param {Object} props.formData - Current NDC form state object containing existing `cpt` and `PropertyDetails` values.
 * @returns {JSX.Element} Property search form, search results list, or selected property summary card.
 */
export const PropertySearchNSummary = ({ config, onSelect, formData }) => {
  const { t } = useTranslation();
  const dispatch = useDispatch();
  const { pathname } = useLocation();

  const userInfo = Digit.UserService.getUser()?.info;
  const userType = userInfo?.type?.toLowerCase() || (window.location.href.includes("/citizen") ? "citizen" : "employee");
  const isCitizen = userType === "citizen";

  // Helper for safe translation with fallback
  const tr = (key, fallback) => {
    const res = t(key);
    return res && res !== key ? res : fallback;
  };

  const isEditScreen = pathname.includes("/modify-application/");

  // Tenants & Cities
  const defaultTenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const { data: globalTenants } = Digit.Hooks.useTenants();

  const allCities = useMemo(() => {
    let raw =
      Digit.SessionStorage.get("NDC_TENANTS") ||
      globalTenants ||
      Digit.SessionStorage.get("initData")?.tenants ||
      Digit.SessionStorage.get("PT_TENANTS") ||
      Digit.SessionStorage.get("TL_TENANTS") ||
      [];

    if (!Array.isArray(raw) || raw.length === 0) {
      if (defaultTenantId) {
        const cleanCode = defaultTenantId.toUpperCase().replace(/\./g, "_");
        const i18nKey = `TENANT_TENANTS_${cleanCode}`;
        const trans = t(i18nKey);
        const name = trans && trans !== i18nKey ? trans : defaultTenantId;
        return [{ code: defaultTenantId, i18nKey, name }];
      }
      return [];
    }

    return raw
      .map((item) => {
        const code = item.code || item.city?.code || defaultTenantId;
        const cleanCode = (code || "").toUpperCase().replace(/\./g, "_");
        const i18nKey = item.i18nKey || `TENANT_TENANTS_${cleanCode}`;
        const trans = t(i18nKey);
        const name = item.name || item.city?.name || (trans && trans !== i18nKey ? trans : code);
        return {
          ...item,
          code,
          i18nKey: trans && trans !== i18nKey ? i18nKey : name,
          name,
        };
      })
      .sort((a, b) => (a?.name || a?.code)?.localeCompare?.(b?.name || b?.code));
  }, [globalTenants, defaultTenantId, t]);

  // URL / API data for pre-fill
  const search = useLocation().search;
  const userUuid = userInfo?.uuid;
  const sessionKey = userUuid ? `NDC_LAST_PROPERTY_ID_${userUuid}` : null;

  const [urlPropertyId] = useState(() => {
    const fromQuery = new URLSearchParams(search).get("propertyId");
    if (fromQuery) return fromQuery;
    if (sessionKey && typeof sessionStorage !== "undefined") {
      const fromSession = sessionStorage.getItem(sessionKey);
      if (fromSession) {
        sessionStorage.removeItem(sessionKey);
        return fromSession;
      }
    }
    return "";
  });
  const apiDataCheck = useSelector((state) => state.ndc.NDCForm?.formData?.responseData);
  const ptFromApi = apiDataCheck?.[0]?.NdcDetails?.find((item) => item.businessService === "PT");

  // Radio Options: "I know my Property ID" vs "I want to search using Door Number"
  const radioOptions = useMemo(
    () => [
      { code: "0", name: tr("PT_KNOW_PTID", "I know my Property ID") },
      { code: "1", name: tr("PT_SEARCH_DOOR_NO", "I want to search using Door Number") },
    ],
    [t]
  );

  const [selectedMode, setSelectedMode] = useState(radioOptions[0]);
  const [selectedCity, setSelectedCity] = useState(null);

  // Search parameters for Mode 0 (Property ID / Mobile / Old ID)
  const [mobileNumber, setMobileNumber] = useState("");
  const [propertyIdSearch, setPropertyIdSearch] = useState(urlPropertyId || "");
  const [oldPropertyId, setOldPropertyId] = useState("");

  // Search parameters for Mode 1 (Door Number / Locality / Name)
  const [selectedLocality, setSelectedLocality] = useState(null);
  const [doorNumber, setDoorNumber] = useState("");
  const [ownerName, setOwnerName] = useState("");

  // Search execution states
  const [isSearching, setIsSearching] = useState(false);
  const [searchResults, setSearchResults] = useState([]);
  const [hasSearched, setHasSearched] = useState(false);

  // Selected property
  const [selectedProperty, setSelectedProperty] = useState(() => {
    if (formData?.cpt?.details && Object.keys(formData?.cpt?.details).length > 0) {
      return formData.cpt.details;
    }
    return null;
  });

  // Property dues & Bill states
  const [propertyDues, setPropertyDues] = useState(() => {
    if (formData?.cpt?.dues && Object.keys(formData?.cpt?.dues).length > 0) {
      return { dues: formData.cpt.dues };
    }
    return { dues: null };
  });

  const [getLoader, setLoader] = useState(false);
  const [billFetchError, setBillFetchError] = useState(false);
  const [getNoDue, setNoDue] = useState(() => {
    if (formData?.cpt?.dues && typeof formData.cpt.dues.totalAmount !== "undefined") {
      return Number(formData.cpt.dues.totalAmount) === 0;
    }
    return false;
  });
  const [getPayDuesButton, setPayDuesButton] = useState(() => {
    if (formData?.cpt?.dues && typeof formData.cpt.dues.totalAmount !== "undefined") {
      return Number(formData.cpt.dues.totalAmount) > 0;
    }
    return false;
  });
  const [showToast, setShowToast] = useState(null);
  const hasFetchedInitialRef = useRef(false);
  const hasRestoredCityRef = useRef(false);
  const lastAutoCheckedPropertyRef = useRef(null);
  const latestFormDataRef = useRef(formData);
  latestFormDataRef.current = formData;

  // Auto-close toast
  useEffect(() => {
    if (!showToast) return;
    const timer = setTimeout(() => setShowToast(null), 3500);
    return () => clearTimeout(timer);
  }, [showToast]);

  // Sync dues into Redux
  useEffect(() => {
    if (propertyDues?.dues) {
      const updated = {
        ...latestFormDataRef.current?.[config.key],
        dues: propertyDues.dues,
      };
      onSelect(config.key, updated);
      dispatch(updateNDCForm(config.key, updated));
    }
  }, [propertyDues]);

  // Automatically check property dues whenever a property is selected/restored without resolved dues
  useEffect(() => {
    const propId = selectedProperty?.propertyId;
    if (!propId) return;
    const propTenantId = selectedProperty?.tenantId;
    if (!propTenantId) return;

    const checkKey = `${propId}|${propTenantId}`;
    const hasResolvedDues =
      propertyDues?.dues && typeof propertyDues.dues.totalAmount !== "undefined";

    if (!hasResolvedDues && !getLoader && lastAutoCheckedPropertyRef.current !== checkKey) {
      lastAutoCheckedPropertyRef.current = checkKey;
      fetchBill(propId, propTenantId);
    }
  }, [selectedProperty?.propertyId, selectedProperty?.tenantId, selectedCity?.code, defaultTenantId]);

  // Re-check pending property dues automatically when user returns from Pay Dues tab
  useEffect(() => {
    const propId = selectedProperty?.propertyId;
    if (!propId || !getPayDuesButton || getLoader) return;
    const propTenantId = selectedProperty?.tenantId;

    const handleFocus = () => {
      fetchBill(propId, propTenantId);
    };

    window.addEventListener("focus", handleFocus);
    return () => window.removeEventListener("focus", handleFocus);
  }, [selectedProperty?.propertyId, selectedProperty?.tenantId, selectedCity?.code, defaultTenantId, getPayDuesButton, getLoader]);

  // Initial fetch & city restore only when coming from saved draft, edit, or payment-return URL
  useEffect(() => {
    const existing = formData?.cpt?.details;
    const prefillTenant = existing?.tenantId || apiDataCheck?.[0]?.tenantId || defaultTenantId;

    if (
      !hasRestoredCityRef.current &&
      !selectedCity &&
      allCities?.length > 0 &&
      ((existing && Object.keys(existing).length > 0) ||
        ptFromApi?.consumerCode ||
        (urlPropertyId && urlPropertyId !== "null" && urlPropertyId !== "undefined"))
    ) {
      const matchedCity = allCities.find((c) => c.code === prefillTenant);
      if (matchedCity) {
        setSelectedCity(matchedCity);
        hasRestoredCityRef.current = true;
      }
    }

    if (hasFetchedInitialRef.current) return;

    if (existing && Object.keys(existing).length > 0) {
      setSelectedProperty(existing);
      hasFetchedInitialRef.current = true;
      return;
    }

    if (!prefillTenant) return;

    if (ptFromApi?.consumerCode) {
      hasFetchedInitialRef.current = true;
      setPropertyIdSearch(ptFromApi.consumerCode);
      fetchInitialProperty(ptFromApi.consumerCode, prefillTenant);
    } else if (urlPropertyId && urlPropertyId !== "null" && urlPropertyId !== "undefined") {
      hasFetchedInitialRef.current = true;
      setPropertyIdSearch(urlPropertyId);
      fetchInitialProperty(urlPropertyId, prefillTenant);
    }
  }, [urlPropertyId, defaultTenantId, ptFromApi?.consumerCode, allCities, selectedCity?.code]);

  /**
   * Fetches and auto-selects an initial property by Property ID when pre-filling
   * from an existing NDC application (`ptFromApi`) or URL/session query parameter.
   *
   * @param {string} pId - Property ID to look up.
   * @param {string} [tenant] - Target tenant ID; falls back to `selectedCity?.code` or `defaultTenantId`.
   * @returns {Promise<void>}
   */
  const fetchInitialProperty = async (pId, tenant) => {
    if (!pId) return;
    const targetTenant = tenant || selectedCity?.code || defaultTenantId;
    if (!targetTenant) return;
    setLoader(true);
    try {
      const res = await Digit.PTService.search({
        tenantId: targetTenant,
        filters: { propertyIds: pId },
        auth: true,
      });
      if (res?.Properties?.[0]) {
        selectProperty(res.Properties[0]);
      }
      setLoader(false);
    } catch (err) {
      console.error("Error fetching initial property:", err);
      setLoader(false);
    }
  };

  /**
   * Fetches Property Tax bill/dues for a property and updates dues state, toast feedback,
   * `PropertyDetails.propertyBillData`, and (via `useEffect`) Redux `formData[config.key].dues`.
   *
   * @param {string} pId - Property ID (`consumerCode`) to fetch the PT bill for.
   * @param {string} [pTenantId] - Tenant ID of the property; falls back to `defaultTenantId`.
   * @returns {Promise<void>}
   */
  const fetchBill = async (pId, pTenantId, propertyDetailsOverride) => {
    if (!pId) return;
    setLoader(true);
    setBillFetchError(false);
    try {
      const result = await Digit.PaymentService.fetchBill(pTenantId || defaultTenantId, {
        businessService: "PT",
        consumerCode: pId,
      });

      const resolvedBill = result?.Bill?.length > 0 ? result.Bill[0] : { totalAmount: 0 };
      const totalAmount = Number(resolvedBill?.totalAmount || 0);

      if (totalAmount > 0) {
        setPayDuesButton(true);
        setNoDue(false);
      } else {
        setNoDue(true);
        setPayDuesButton(false);
      }

      setPropertyDues({ dues: resolvedBill });
      const currentPropertyDetails =
        latestFormDataRef.current?.PropertyDetails && Object.keys(latestFormDataRef.current.PropertyDetails).length > 0
          ? latestFormDataRef.current.PropertyDetails
          : propertyDetailsOverride || {};
      onSelect("PropertyDetails", {
        ...currentPropertyDetails,
        propertyBillData: {
          isLoading: false,
          billData: resolvedBill,
        },
      });
      setLoader(false);
    } catch (err) {
      console.error("Error fetching PT bill:", err);
      setLoader(false);
      setBillFetchError(true);
      setShowToast({
        error: true,
        label: tr("NDC_MESSAGE_FETCH_FAILED"),
      });
    }
  };

  /**
   * Validates inputs for the active search mode (`"0"` ID/mobile search or `"1"` locality/door/name search),
   * enforces server-side `mobileNumber` scoping in the citizen flow unless querying by exact `propertyIds`,
   * queries properties via `Digit.PTService.search`, and populates `searchResults`.
   *
   * @returns {Promise<void>}
   */
  const handleSearch = async () => {
    const currentCityCode = selectedCity?.code;
    if (!currentCityCode) {
      setShowToast({ error: true, label: tr("NDC_PLEASE_SELECT_CITY", "Please select city") });
      return;
    }

    const filters = {};
    if (selectedMode?.code === "0") {
      if (!mobileNumber?.trim() && !propertyIdSearch?.trim() && !oldPropertyId?.trim()) {
        setShowToast({ error: true, label: tr("PT_PROVIDE_ONE_MORE_PARAM", "Provide atleast one search parameter") });
        return;
      }
      if (mobileNumber?.trim()) filters.mobileNumber = mobileNumber.trim();
      if (propertyIdSearch?.trim()) filters.propertyIds = propertyIdSearch.trim();
      if (oldPropertyId?.trim()) filters.oldPropertyId = oldPropertyId.trim();
    } else {
      if (!selectedLocality && !doorNumber?.trim() && !ownerName?.trim()) {
        setShowToast({ error: true, label: tr("PT_PROVIDE_ONE_MORE_PARAM", "Provide atleast one search parameter") });
        return;
      }
      if (selectedLocality?.code) filters.locality = selectedLocality.code;
      if (doorNumber?.trim()) filters.doorNo = doorNumber.trim();
      if (ownerName?.trim()) filters.name = ownerName.trim();
    }

    // Scope non-propertyId citizen searches on the server using the logged-in user's mobile
    // so other owners' PII is never fetched into the browser
    if (isCitizen && !filters.propertyIds) {
      const loggedInMobile = userInfo?.mobileNumber ? String(userInfo.mobileNumber).trim() : "";
      if (!loggedInMobile || (filters.mobileNumber && filters.mobileNumber !== loggedInMobile)) {
        setHasSearched(true);
        setSearchResults([]);
        setShowToast({
          error: true,
          label: tr("CS_PT_NO_PROPERTIES_FOUND", "No properties found for the given criteria"),
        });
        return;
      }
      filters.mobileNumber = loggedInMobile;
    }

    setIsSearching(true);
    setHasSearched(true);
    setSearchResults([]);

    try {
      const response = await Digit.PTService.search({
        tenantId: currentCityCode,
        filters,
        auth: true,
      });

      let properties = response?.Properties || [];

      // For citizen flow, limit results to the logged-in user's properties unless searching by exact Property ID
      if (isCitizen && !filters.propertyIds) {
        const loggedInMobile = userInfo?.mobileNumber;
        const loggedInUuid = userInfo?.uuid;

        properties = properties.filter((prop) =>
          prop.owners?.some(
            (owner) =>
              (loggedInMobile && String(owner.mobileNumber).trim() === String(loggedInMobile).trim()) ||
              (loggedInUuid && owner.uuid === loggedInUuid)
          )
        );
      }

      setSearchResults(properties);
      if (properties.length === 0) {
        setShowToast({
          error: true,
          label: tr("CS_PT_NO_PROPERTIES_FOUND", "No properties found for the given criteria"),
        });
      }
      setIsSearching(false);
    } catch (err) {
      console.error("Error searching properties:", err);
      setIsSearching(false);
      setShowToast({
        error: true,
        label: err?.response?.data?.Errors?.[0]?.message || tr("PT_SEARCH_ERROR", "Failed to search property"),
      });
    }
  };

  /**
   * Selects a property from search results or initial load, updates `formData[config.key]` via `onSelect`
   * and Redux `updateNDCForm`, and resets/populates `"PropertyDetails"` with the primary owner's contact
   * details, formatted address, and empty connection/license arrays.
   *
   * @param {Object} prop - Selected property object returned by PT search.
   * @returns {void}
   */
  const selectProperty = (prop) => {
    if (!prop) return;
    setSelectedProperty(prop);
    setSearchResults([]);
    setHasSearched(false);
    setNoDue(false);
    setPayDuesButton(false);
    setBillFetchError(false);
    setPropertyDues({ dues: null });

    const updatedCpt = {
      ...latestFormDataRef.current?.[config.key],
      id: prop.propertyId,
      details: prop,
      dues: null,
    };
    onSelect(config.key, updatedCpt);
    dispatch(updateNDCForm(config.key, updatedCpt));

    const primaryOwner = prop.owners?.find((o) => o.status !== "INACTIVE") || prop.owners?.[0];
    const initialPropertyDetails = {
      email: primaryOwner?.emailId || "",
      propertyBillData: {
        isLoading: false,
        billData: {},
      },
      waterConnection: [],
      sewerageConnection: [],
      tradeLicense: [],
      firstName: primaryOwner?.name || "",
      mobileNumber: primaryOwner?.mobileNumber || "",
      address: getAddress(prop.address, t) || "",
    };
    onSelect("PropertyDetails", initialPropertyDetails);

    const propTenantId = prop.tenantId;
    lastAutoCheckedPropertyRef.current = `${prop.propertyId}|${propTenantId}`;
    fetchBill(prop.propertyId, propTenantId, initialPropertyDetails);
  };

  /**
   * Clears the currently selected property, dues status, and search results; resets `formData[config.key]`
   * in both FormComposer (`onSelect`) and Redux (`updateNDCForm`); and resets `"PropertyDetails"` to empty defaults.
   *
   * @returns {void}
   */
  const handleChangeProperty = () => {
    setSelectedProperty(null);
    setNoDue(false);
    setPayDuesButton(false);
    setBillFetchError(false);
    setPropertyDues({ dues: null });
    setSearchResults([]);
    setHasSearched(false);
    lastAutoCheckedPropertyRef.current = null;

    const updatedCpt = {
      ...latestFormDataRef.current?.[config.key],
      id: "",
      details: null,
      dues: null,
    };
    onSelect(config.key, updatedCpt);
    dispatch(updateNDCForm(config.key, updatedCpt));

    onSelect("PropertyDetails", {
      email: "",
      propertyBillData: {
        isLoading: false,
        billData: {},
      },
      waterConnection: [],
      sewerageConnection: [],
      tradeLicense: [],
      firstName: "",
      mobileNumber: "",
      address: "",
    });
  };

  if (isEditScreen) {
    return <React.Fragment />;
  }

  return (
    <React.Fragment>
      <div className="ndc-generic-search-container">
        {/* =====================================================
            VIEW 1: SELECTED PROPERTY CARD
        ====================================================== */}
        {selectedProperty ? (
          <div className="ndc-selected-prop-card">
            <div className="ndc-selected-prop-header">
              <div className="ndc-selected-prop-title">
                <svg width="20" height="20" viewBox="0 0 20 20" fill="none" xmlns="http://www.w3.org/2000/svg">
                  <path
                    d="M10 0C4.48 0 0 4.48 0 10C0 15.52 4.48 20 10 20C15.52 20 20 15.52 20 10C20 4.48 15.52 0 10 0ZM8 15L3 10L4.41 8.59L8 12.17L15.59 4.58L17 6L8 15Z"
                    fill="#00703C"
                  />
                </svg>
                <span>{tr("PT_SELECTED_PROPERTY", "Selected Property")}</span>
              </div>
              <button type="button" className="ndc-change-prop-btn" onClick={handleChangeProperty}>
                {tr("PT_CHANGE_PROPERTY", "Change Property")}
              </button>
            </div>

            <div className="ndc-selected-prop-grid">
              <div>
                <strong>{tr("PT_PROPERTY_ID", "Property ID")}:</strong> {selectedProperty.propertyId}
              </div>
              <div>
                <strong>{tr("PT_OWNER_NAME", "Owner Name")}:</strong>{" "}
                {selectedProperty.owners?.map((o) => o.name).filter(Boolean).join(", ") || tr("NA", "NA")}
              </div>
              <div className="ndc-selected-prop-full">
                <strong>{tr("PT_ADDRESS", "Address")}:</strong> {getAddress(selectedProperty.address, t)}
              </div>
            </div>

            {/* DUES STATUS BADGE */}
            <div className="ndc-dues-status-wrapper" style={{ marginTop: "14px" }}>
              {(getLoader || (!getNoDue && !getPayDuesButton && !billFetchError)) && (
                <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                  <Loader />
                  <span>{tr("CS_INBOX_SEARCH_LOADING", "Checking property dues...")}</span>
                </div>
              )}

              {!getLoader && billFetchError && !getNoDue && !getPayDuesButton && (
                <button
                  type="button"
                  className="submit-bar ndc-action-button"
                  style={{ width: "auto", minWidth: "120px", padding: "0 16px" }}
                  onClick={() => fetchBill(selectedProperty.propertyId, selectedProperty.tenantId || selectedCity?.code || defaultTenantId)}
                >
                  {tr("CS_COMMON_RETRY")}
                </button>
              )}

              {!getLoader && getNoDue && (
                <div className="ndc-badge-no-dues">
                  ✓ {tr("NO_DUES_FOUND_FOR_PROPERTY", "No dues found for property")}
                </div>
              )}

              {!getLoader && getPayDuesButton && (() => {
                const propertyTenantId = selectedProperty.tenantId || selectedCity?.code || defaultTenantId;
                const isEmployee = window.location.href.includes("/employee") || !isCitizen;
                const queryParams = `?tenantId=${encodeURIComponent(propertyTenantId)}&propertyId=${encodeURIComponent(selectedProperty.propertyId)}&fromNDC=true`;
                const payDuesPath = isEmployee
                  ? `/upyog-ui/employee/payment/collect/PT/${selectedProperty.propertyId}/${propertyTenantId}${queryParams}`
                  : `/upyog-ui/citizen/payment/collect/PT/${selectedProperty.propertyId}${queryParams}`;

                return (
                  <div style={{ display: "flex", alignItems: "center", gap: "10px", flexWrap: "wrap" }}>
                    <div className="ndc-badge-dues-pending">
                      {tr("PT_DUES_PENDING", "Dues Pending")}: Rs. {propertyDues?.dues?.totalAmount}
                    </div>
                    <Link
                      to={payDuesPath}
                      target="_blank"
                      rel="noreferrer"
                    >
                      <button type="button" className="submit-bar ndc-action-button">
                        {tr("PAY_DUES", "Pay Dues")}
                      </button>
                    </Link>
                  </div>
                );
              })()}
            </div>
          </div>
        ) : (
          /* =====================================================
              VIEW 2: GENERIC SEARCH PROPERTY FORM
          ====================================================== */
          <div>
            <div className="ndc-generic-search-title">
              {tr("SEARCH_PROPERTY", "Search Property")}
            </div>

            {/* Radio Mode Selection */}
            <div className="ndc-generic-radio-group">
              <RadioButtons
                selectedOption={selectedMode}
                onSelect={(d) => {
                  setSelectedMode(d);
                  setSearchResults([]);
                  setHasSearched(false);
                }}
                optionsKey="name"
                options={radioOptions}
              />
            </div>

            {/* City Dropdown */}
            <div className="ndc-search-city-container">
              <label>
                {tr("PT_SELECT_CITY", "City")} <span style={{ color: "#a82227" }}>*</span>
              </label>
              <Dropdown
                selected={selectedCity}
                select={(d) => {
                  hasRestoredCityRef.current = true;
                  setSelectedCity(d);
                  setSelectedLocality(null);
                }}
                option={allCities || []}
                optionKey="i18nKey"
                placeholder={tr("NDC_SELECT_CITY_PLACEHOLDER", "Select City")}
                t={t}
              />
            </div>

            {/* Search Parameters Box */}
            <div className="ndc-generic-search-box">
              <div className="ndc-generic-search-box-title">
                {tr("PT_PROVIDE_ONE_MORE_PARAM", "Provide atleast one search parameter")}
              </div>

              {selectedMode?.code === "0" ? (
                /* Mode 0: Mobile / Property ID / Old ID */
                <div>
                  <div className="ndc-search-input-group">
                    <label>{tr("PT_OWNER_MOB_NO_LABEL", "Owner's mobile number")}</label>
                    <TextInput
                      type="mobileNumber"
                      value={mobileNumber}
                      onChange={(e) => setMobileNumber(e.target.value)}
                      placeholder={tr("CORE_COMMON_MOBILE_NUMBER_PLACEHOLDER", "Enter 10 digit mobile number")}
                    />
                  </div>

                  <div className="ndc-search-or-text">(or)</div>

                  <div className="ndc-search-input-group">
                    <label>{tr("PT_PROPERTY_ID", "Property ID")}</label>
                    <TextInput
                      type="text"
                      value={propertyIdSearch}
                      onChange={(e) => setPropertyIdSearch(e.target.value)}
                      placeholder={tr("PT_PROPERTY_ID_PLACEHOLDER", "Enter Property ID")}
                    />
                  </div>

                  <div className="ndc-search-or-text">(or)</div>

                  <div className="ndc-search-input-group">
                    <label>{tr("PT_PROPERTY_ADDRESS_OLDPID", "Old property ID")}</label>
                    <TextInput
                      type="text"
                      value={oldPropertyId}
                      onChange={(e) => setOldPropertyId(e.target.value)}
                      placeholder={tr("PT_OLD_PROPERTY_ID_PLACEHOLDER", "Enter Old Property ID")}
                    />
                  </div>
                </div>
              ) : (
                /* Mode 1: Locality / Door Number / Owner Name */
                <div>
                  <div className="ndc-search-input-group">
                    <label>
                      {tr("PT_SELECT_LOCALITY", "Select Locality")} <span style={{ color: "#a82227" }}>*</span>
                    </label>
                    <Localities
                      selectLocality={(d) => setSelectedLocality(d)}
                      tenantId={selectedCity?.code}
                      boundaryType="revenue"
                      keepNull={false}
                      optionCardStyles={{ height: "250px", overflow: "auto", zIndex: "100", maxHeight: "250px" }}
                      selected={selectedLocality}
                      disable={!selectedCity?.code}
                      disableLoader={true}
                    />
                  </div>

                  <div className="ndc-search-input-group" style={{ marginTop: "14px" }}>
                    <label>{tr("PT_DOOR_NUM_LABEL", "Door Number")}</label>
                    <TextInput
                      type="text"
                      value={doorNumber}
                      onChange={(e) => setDoorNumber(e.target.value)}
                      placeholder={tr("PT_DOOR_NUMBER_PLACEHOLDER", "Enter Door Number")}
                    />
                  </div>

                  <div className="ndc-search-input-group">
                    <label>{tr("PT_COMMON_PAYEE_NAME", "Owner's Name")}</label>
                    <TextInput
                      type="text"
                      value={ownerName}
                      onChange={(e) => setOwnerName(e.target.value)}
                      placeholder={tr("PT_OWNER_NAME_PLACEHOLDER", "Enter Owner Name")}
                    />
                  </div>
                </div>
              )}

              {/* Search Button */}
              <div style={{ marginTop: "16px" }}>
                <button
                  type="button"
                  className="ndc-search-btn"
                  onClick={handleSearch}
                  disabled={isSearching}
                >
                  {isSearching ? tr("CS_INBOX_SEARCH_LOADING", "Searching...") : tr("PT_HOME_SEARCH_RESULTS_BUTTON_SEARCH", "Search")}
                </button>
              </div>
            </div>

            {/* Loader */}
            {isSearching && (
              <div style={{ padding: "16px 0", textAlign: "center" }}>
                <Loader />
              </div>
            )}

            {/* Search Results Display */}
            {!isSearching && searchResults.length > 0 && (
              <div className="ndc-search-results-wrapper">
                <div className="ndc-search-results-header">
                  {tr("CS_SEARCH_RESULTS", "Search Results")} ({searchResults.length})
                </div>

                {searchResults.map((prop, idx) => (
                  <div key={prop.propertyId || idx} className="ndc-prop-result-card">
                    <div style={{ flex: 1 }}>
                      <div className="ndc-prop-info-title">{prop.propertyId}</div>
                      <div className="ndc-prop-info-detail">
                        <strong>{tr("PT_OWNER_NAME", "Owner")}:</strong>{" "}
                        {prop.owners?.map((o) => o.name).filter(Boolean).join(", ") || tr("NA", "NA")}
                      </div>
                      <div className="ndc-prop-info-detail">
                        <strong>{tr("CORE_COMMON_MOBILE_NUMBER", "Mobile")}:</strong>{" "}
                        {maskMobileNumber(prop.owners?.[0]?.mobileNumber) || tr("NA", "NA")}
                      </div>
                      <div className="ndc-prop-info-detail">
                        <strong>{tr("PT_ADDRESS", "Address")}:</strong> {getAddress(prop.address, t)}
                      </div>
                    </div>

                    <button
                      type="button"
                      className="ndc-prop-select-btn"
                      onClick={() => selectProperty(prop)}
                    >
                      {tr("CS_COMMON_SELECT", "Select")}
                    </button>
                  </div>
                ))}
              </div>
            )}

            {/* Zero Results Feedback */}
            {!isSearching && hasSearched && searchResults.length === 0 && (
              <div style={{ padding: "12px", background: "#fff3cd", border: "1px solid #ffeeba", borderRadius: "4px", color: "#856404", fontSize: "13px", marginTop: "10px" }}>
                {tr("CS_PT_NO_PROPERTIES_FOUND", "No properties found for the given search criteria.")}
              </div>
            )}
          </div>
        )}

        {/* Global Toast */}
        {showToast && (
          <Toast
            isDleteBtn={true}
            labelClassName="ndc-label-width-100"
            error={showToast.error}
            warning={showToast.warning}
            label={showToast.label}
            onClose={() => setShowToast(null)}
          />
        )}
      </div>

      {(getLoader) && <Loader page={true} />}
    </React.Fragment>
  );
};

export default PropertySearchNSummary;
