import React, { useEffect, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import {
  CardLabel,
  CardText,
  CustomButton,
  Dropdown,
  FormStep,
  Loader,
  TextInput,
} from "../index";

const DEFAULT_REQUIRED_FIELDS = {
  houseNo: true,
  houseName: false,
  streetName: true,
  addressLine1: true,
  addressLine2: false,
  landmark: true,
  city: true,
  locality: true,
  ward: false,
  pincode: true,
};

const DEFAULT_LABELS = {
  savedAddresses: "COMMON_SAVED_ADDRESSES",
  addAddress: "COMMON_ADD_ADDRESS",
  noSavedAddress: "COMMON_NO_SAVED_ADDRESS_FOUND",
  selected: "COMMON_SELECTED",
  back: "CS_COMMON_BACK",
  loadMore: "COMMON_LOAD_MORE",
  houseNo: "COMMON_HOUSE_NO",
  houseName: "COMMON_HOUSE_NAME",
  streetName: "COMMON_STREET_NAME",
  addressLine1: "COMMON_ADDRESS_LINE1",
  addressLine2: "COMMON_ADDRESS_LINE2",
  landmark: "COMMON_LANDMARK",
  city: "COMMON_CITY",
  locality: "COMMON_LOCALITY",
  ward: "COMMON_WARD",
  pincode: "COMMON_ADDRESS_PINCODE",
};

const EMPTY_ADDRESS = {
  houseNo: "",
  houseName: "",
  streetName: "",
  addressLine1: "",
  addressLine2: "",
  landmark: "",
  city: null,
  locality: null,
  ward: "",
  pincode: "",
};

const ADDRESS_FIELDS = [
  {
    name: "houseNo",
    type: "text",
    placeholder: "COMMON_ENTER_HOUSE_NO",
    pattern: "^[a-zA-Z0-9 ,\\-]+$",
    errorTitle: "COMMON_HOUSE_NO_ERROR_MESSAGE",
  },
  {
    name: "houseName",
    type: "text",
    placeholder: "COMMON_ENTER_HOUSE_NAME",
  },
  {
    name: "streetName",
    type: "text",
    placeholder: "COMMON_ENTER_STREET_NAME",
    pattern: "^[a-zA-Z0-9 ,\\-]+$",
    errorTitle: "COMMON_STREET_NAME_ERROR_MESSAGE",
  },
  {
    name: "addressLine1",
    type: "text",
    placeholder: "COMMON_ENTER_ADDRESS",
  },
  {
    name: "addressLine2",
    type: "text",
    placeholder: "COMMON_ENTER_ADDRESS",
  },
  {
    name: "city",
    type: "dropdown",
    placeholder: "COMMON_SELECT",
  },
  {
    name: "locality",
    type: "dropdown",
    placeholder: "COMMON_SELECT",
  },
  {
    name: "ward",
    type: "text",
    placeholder: "COMMON_ENTER_WARD",
  },
  {
    name: "pincode",
    type: "text",
    placeholder: "COMMON_ENTER_PINCODE",
    pattern: "^[0-9]{6}$",
    errorTitle: "CORE_COMMON_PINCODE_INVALID",
    digitsOnly: true,
    minLength: 6,
    maxLength: 6,
  },
  {
    name: "landmark",
    type: "text",
    placeholder: "COMMON_ENTER_LANDMARK",
    pattern: "^[a-zA-Z0-9 ,\\-]+$",
    errorTitle: "COMMON_LANDMARK_ERROR_MESSAGE",
  },
];

const convertToObject = (val) => (val ? { i18nKey: val, code: val, value: val } : null);

const normalizeInitialAddress = (data) => ({
  houseNo: data?.houseNo || "",
  houseName: data?.houseName || "",
  streetName: data?.streetName || "",
  addressLine1: data?.addressLine1 || "",
  addressLine2: data?.addressLine2 || "",
  landmark: data?.landmark || "",
  city: data?.city ? (typeof data.city === "object" ? data.city : convertToObject(data.city)) : null,
  locality: data?.locality
    ? typeof data.locality === "object"
      ? data.locality
      : convertToObject(data.locality)
    : null,
  ward: data?.ward || "",
  pincode: data?.pincode ? String(data.pincode) : "",
});

/**
 * Reusable Address Details component with saved profile address lookup.
 *
 * Fetches active saved addresses via `Digit.UserService.userProfileSearch` (`include: ["ADDRESS"]`)
 * and renders a segmented pill toggle between:
 * - **Saved Addresses** — selectable cards with pagination (`pageSize`, default `5`).
 * - **Add Address** — inline 2-column form (`houseNo`, `houseName`, `streetName`, `addressLine1`,
 *   `addressLine2`, `city`, `locality`, `ward`, `pincode`, `landmark`).
 *
 * If no active saved addresses exist (or the lookup fails), the component automatically switches
 * to the **Add Address** tab.
 *
 * ### Props
 * @param {Function} props.t - Translation function from `useTranslation()`.
 * @param {Object} [props.config={}] - Wizard step configuration object.
 *   - `key` (`string`): Session/form key passed back to `onSelect(config.key, payload, false)`.
 *   - `texts` (`Object`): `{ header, cardText, submitBarLabel }`.
 *   - `labels` (`Object`): Optional i18n label overrides (same keys as `props.labels`).
 *   - `disableFields` (`Object`): Optional boolean map (same keys as `props.disableFields`).
 *   - `requiredFields` (`Object`): Optional boolean map (same keys as `props.requiredFields`).
 * @param {Function} props.onSelect - Called on Next button click:
 *   - With `config.key`: `onSelect(config.key, addressPayload, false)`
 *   - Without `config.key`: `onSelect(addressPayload)`
 * @param {Object} [props.addressData] - Pre-filled address object (e.g. `params?.address` on Back navigation):
 *   ```js
 *   {
 *     addressId: "addr-123" | null,      // Set when an existing saved address was selected
 *     houseNo: "12A",
 *     houseName: "Nikhil",
 *     streetName: "Connaught Place",
 *     addressLine1: "Block B",
 *     addressLine2: "Near Central Park",
 *     city: "dl.mcd" | { code, name, i18nKey },
 *     locality: "LOC001" | { code, i18nKey },
 *     ward: "Ward 5",
 *     pincode: "110001",
 *     landmark: "Opposite Metro Gate 2",
 *   }
 *   ```
 * @param {Object} [props.labels={}] - Custom i18n key overrides:
 *   Available keys: `savedAddresses`, `addAddress`, `noSavedAddress`, `selected`, `loadMore`,
 *   `houseNo`, `houseName`, `streetName`, `addressLine1`, `addressLine2`, `landmark`,
 *   `city`, `locality`, `ward`, `pincode`.
 * @param {Object} [props.disableFields={}] - Boolean map to disable specific fields
 *   (e.g. `{ city: true, pincode: true }`).
 * @param {Object} [props.requiredFields={}] - Override default required flags.
 *   Defaults: `houseNo`, `streetName`, `addressLine1`, `landmark`, `city`, `locality`, `pincode` = `true`;
 *   `houseName`, `addressLine2`, `ward` = `false`.
 * @param {string} [props.userUuid] - Target citizen UUID for saved address lookup (defaults to logged-in `user.uuid`).
 * @param {string} [props.tenantId] - Tenant ID override for `userProfileSearch`.
 * @param {Array} [props.cities] - Custom cities list override (defaults to `Digit.Hooks.useTenants()`).
 * @param {number} [props.pageSize=5] - Number of saved address cards shown per Load More batch.
 * @param {Function} [props.onAddressSelect] - Optional callback fired immediately when a saved card is clicked
 *   with `{ addressId, isExistingAddress: true, ...addressFields, rawAddress }`.
 *
 * ### Output Payload (`addressPayload` passed to `onSelect`)
 * ```js
 * {
 *   addressId: "addr-123" | null,        // Saved address ID if existing, else null
 *   isExistingAddress: true | false,     // Whether a saved card was chosen
 *   houseNo: "12A",
 *   houseName: "Nikhil",
 *   streetName: "Connaught Place",
 *   addressLine1: "Block B",
 *   addressLine2: "Near Central Park",
 *   landmark: "Opposite Metro Gate 2",
 *   city: { code, name, i18nKey, ... },
 *   locality: { code, i18nKey, ... },
 *   ward: "Ward 5",
 *   pincode: "110001",
 * }
 * ```
 *
 * ### Example 1: Wizard Config (`citizenconfig.js` + `Module.js`)
 * ```js
 * // 1. Module.js
 * import { UserAddressDetails } from "@nudmcdgnpm/digit-ui-react-components";
 * const componentsToRegister = { UserAddressDetails, ... };
 *
 * // 2. citizenconfig.js
 * {
 *   route: "address",
 *   component: "UserAddressDetails",
 *   key: "address",
 *   type: "component",
 *   nextStep: null,
 *   texts: {
 *     header: "EWASTE_LOCATION_DETAILS",
 *     submitBarLabel: "EWASTE_COMMON_NEXT",
 *   },
 *   labels: {
 *     savedAddresses: "EWASTE_SAVED_ADDRESSES",
 *     addAddress: "EWASTE_ADD_ADDRESS",
 *     houseNo: "EWASTE_HOUSE_NO",
 *     houseName: "EWASTE_HOUSE_NAME",
 *     streetName: "EWASTE_STREET_NAME",
 *     addressLine1: "EWASTE_ADDRESS_LINE1",
 *     addressLine2: "EWASTE_ADDRESS_LINE2",
 *     landmark: "EWASTE_LANDMARK",
 *     city: "MYCITY_CODE_LABEL",
 *     locality: "EWASTE_LOCALITY",
 *     ward: "EWASTE_WARD",
 *     pincode: "EWASTE_ADDRESS_PINCODE",
 *   },
 *   requiredFields: {
 *     landmark: false,
 *     addressLine2: false,
 *   },
 *   disableFields: {
 *     // city: true,
 *   },
 * }
 * ```
 *
 * ### Example 2: Direct JSX Usage
 * ```jsx
 * <UserAddressDetails
 *   t={t}
 *   config={{ key: "address", texts: { header: "COMMON_ADDRESS_DETAILS", submitBarLabel: "COMMON_NEXT" } }}
 *   addressData={params?.address}
 *   labels={{ houseNo: "MY_HOUSE_NO", streetName: "MY_STREET_NAME" }}
 *   disableFields={{ city: false }}
 *   requiredFields={{ landmark: false }}
 *   userUuid={selectedCitizen?.uuid}
 *   pageSize={5}
 *   onAddressSelect={(selected) => console.log("Picked saved address:", selected)}
 *   onSelect={(key, data) => setParams((prev) => ({ ...prev, [key]: data }))}
 * />
 * ```
 */
const UserAddressDetails = ({
  t,
  config = {},
  onSelect,
  addressData,
  labels = {},
  disableFields = {},
  requiredFields = {},
  userUuid,
  tenantId: tenantIdProp,
  cities: citiesProp,
  pageSize = 5,
  onAddressSelect,
}) => {
  const { control } = useForm();
  const user = Digit.UserService.getUser()?.info;
  const { data: fetchedTenants } = Digit.Hooks.useTenants();
  const allCities = citiesProp || fetchedTenants || [];
  const tenantId =
    tenantIdProp ||
    Digit.ULBService.getCitizenCurrentTenant(true) ||
    Digit.ULBService.getCurrentTenantId();

  const fieldLabels = { ...DEFAULT_LABELS, ...(config?.labels || {}), ...labels };
  const fieldDisabled = { ...(config?.disableFields || {}), ...disableFields };
  const fieldRequired = { ...DEFAULT_REQUIRED_FIELDS, ...(config?.requiredFields || {}), ...requiredFields };
  const inputStyles = { width: "100%" };

  const hasNewAddressData = Boolean(
    addressData &&
      !addressData.addressId &&
      (addressData.houseNo || addressData.streetName || addressData.addressLine1 || addressData.pincode)
  );

  const [selectedAddressId, setSelectedAddressId] = useState(addressData?.addressId || null);
  const [address, setAddress] = useState(() => normalizeInitialAddress(addressData));
  const [savedAddresses, setSavedAddresses] = useState([]);
  const [isLoadingAddresses, setIsLoadingAddresses] = useState(false);
  const [activeTab, setActiveTab] = useState(hasNewAddressData ? "new" : "saved");
  const [currentPage, setCurrentPage] = useState(1);

  useEffect(() => {
    if (!addressData) return;
    if (addressData.addressId !== undefined) setSelectedAddressId(addressData.addressId);
    setAddress(normalizeInitialAddress(addressData));
    if (
      !addressData.addressId &&
      (addressData.houseNo || addressData.streetName || addressData.addressLine1 || addressData.pincode)
    ) {
      setActiveTab("new");
    }
  }, [addressData]);

  const targetUserUuid = userUuid || user?.uuid;

  useEffect(() => {
    let isMounted = true;
    const fetchSavedAddresses = async () => {
      if (!targetUserUuid || !Digit?.UserService?.userProfileSearch) {
        setActiveTab("new");
        return;
      }
      setIsLoadingAddresses(true);
      try {
        const response = await Digit.UserService.userProfileSearch(
          tenantId,
          {
            uuid: targetUserUuid,
            include: ["ADDRESS"],
          },
          {}
        );
        if (!isMounted) return;
        const addresses = response?.user?.[0]?.addresses || [];
        const activeAddresses = addresses.filter((addr) => addr && addr.status !== "inactive");
        setSavedAddresses(activeAddresses);
        if (activeAddresses.length === 0) {
          setSelectedAddressId(null);
          setActiveTab("new");
        }
      } catch (err) {
        if (!isMounted) return;
        setSavedAddresses([]);
        setSelectedAddressId(null);
        setActiveTab("new");
      } finally {
        if (isMounted) setIsLoadingAddresses(false);
      }
    };
    fetchSavedAddresses();
    return () => {
      isMounted = false;
    };
  }, [tenantId, targetUserUuid]);

  const { data: fetchedLocalities } = Digit.Hooks.useBoundaryLocalities(
    address.city?.code,
    "revenue",
    {
      enabled: Boolean(address.city?.code),
    },
    t
  );

  const sortByLabel = (a, b) =>
    t(a.i18nKey).localeCompare(t(b.i18nKey), undefined, {
      sensitivity: "base",
    });

  const sortedCities = [...allCities].sort(sortByLabel);

  const structuredLocality = (fetchedLocalities || [])
    .map((local) => ({
      i18nKey: local.code,
      code: local.code,
      label: local.label,
      area: local.area,
      boundaryNum: local.boundaryNum,
    }))
    .sort(sortByLabel);

  const dropdownOptions = {
    city: sortedCities,
    locality: structuredLocality,
  };

  const updateField = (name, value) => {
    setAddress((prev) => ({
      ...prev,
      [name]: value,
      ...(name === "city" ? { locality: null } : {}),
    }));
  };

  const selectSavedAddress = (addr) => {
    const matchedCity =
      allCities.find((c) => c?.city?.code === addr?.city) || {
        code: addr?.city,
        i18nKey: addr?.city,
        city: { code: addr?.city, name: addr?.city },
      };
    const nextAddress = {
      houseNo: addr?.houseNumber || "",
      houseName: addr?.houseName || "",
      streetName: addr?.streetName || "",
      addressLine1: addr?.address || "",
      addressLine2: addr?.address2 || "",
      landmark: addr?.landmark || "",
      city: matchedCity,
      locality: addr?.locality ? { code: addr.locality, i18nKey: addr.locality } : null,
      ward: addr?.ward || "",
      pincode: addr?.pinCode || "",
    };

    setSelectedAddressId(addr?.id || null);
    setAddress(nextAddress);

    if (onAddressSelect) {
      onAddressSelect({
        addressId: addr?.id || null,
        isExistingAddress: true,
        ...nextAddress,
        rawAddress: addr,
      });
    }
  };

  const handleTabChange = (tab) => {
    setActiveTab(tab);
    if (tab === "new" && selectedAddressId) {
      setSelectedAddressId(null);
      setAddress(EMPTY_ADDRESS);
    }
  };

  const isFormDisabled = ADDRESS_FIELDS.some(({ name }) => {
    if (!fieldRequired[name]) return false;
    const value = address[name];
    if (name === "pincode") return !/^\d{6}$/.test(value);
    return typeof value === "object" ? !value?.code : !value;
  });

  const goNext = () => {
    const addressStep = {
      addressId: selectedAddressId,
      isExistingAddress: Boolean(selectedAddressId),
      ...address,
    };
    if (onSelect) {
      if (config?.key) {
        onSelect(config.key, addressStep, false);
      } else {
        onSelect(addressStep);
      }
    }
  };

  const onSkip = () => {
    if (onSelect) onSelect();
  };

  const renderField = (field) => {
    const { name, type, placeholder, pattern, errorTitle, digitsOnly, minLength, maxLength } = field;
    const isRequired = fieldRequired[name];
    const isDisabled = fieldDisabled[name];

    if (type === "dropdown") {
      return (
        <Controller
          control={control}
          name={name}
          defaultValue={address[name]}
          rules={isRequired ? { required: t("CORE_COMMON_REQUIRED_ERRMSG") } : {}}
          render={() => (
            <Dropdown
              className="form-field"
              selected={address[name]}
              select={(val) => updateField(name, val)}
              option={dropdownOptions[name]}
              disable={isDisabled}
              optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
              optionKey="i18nKey"
              t={t}
              style={inputStyles}
              placeholder={t(placeholder)}
            />
          )}
        />
      );
    }

    const validationProps =
      pattern || isRequired
        ? {
            ValidationRequired: isRequired,
            validation: {
              isRequired,
              type,
              ...(pattern ? { pattern } : {}),
              ...(errorTitle ? { title: t(errorTitle) } : {}),
            },
          }
        : { ValidationRequired: false };

    return (
      <TextInput
        t={t}
        type={type}
        isMandatory={false}
        optionKey="i18nKey"
        name={name}
        value={address[name]}
        disable={isDisabled}
        style={inputStyles}
        placeholder={t(placeholder)}
        onChange={(e) => {
          const val = digitsOnly ? e.target.value.replace(/\D/g, "").slice(0, maxLength) : e.target.value;
          updateField(name, val);
        }}
        minlength={minLength}
        maxlength={maxLength}
        {...validationProps}
      />
    );
  };

  const isNextDisabled = activeTab === "saved" ? !selectedAddressId || isFormDisabled : isFormDisabled;
  const totalPages = Math.ceil(savedAddresses.length / pageSize);
  const paginatedAddresses = savedAddresses.slice((currentPage - 1) * pageSize, currentPage * pageSize);

  return (
    <FormStep config={config} onSelect={goNext} onSkip={onSkip} t={t} isDisabled={isNextDisabled}>
      <div className="user-address-details-toggle-wrap">
        <div className="user-address-details-toggle" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === "saved"}
            className={`user-address-details-toggle-btn${activeTab === "saved" ? " user-address-details-toggle-btn--active" : ""}`}
            onClick={() => handleTabChange("saved")}
          >
            {t(fieldLabels.savedAddresses)}
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === "new"}
            className={`user-address-details-toggle-btn${activeTab === "new" ? " user-address-details-toggle-btn--active" : ""}`}
            onClick={() => handleTabChange("new")}
          >
            {t(fieldLabels.addAddress)}
          </button>
        </div>
      </div>

      {activeTab === "saved" ? (
        isLoadingAddresses ? (
          <Loader />
        ) : savedAddresses.length === 0 ? (
          <div className="user-address-details-empty-wrap">
            <CardText>{t(fieldLabels.noSavedAddress)}</CardText>
          </div>
        ) : (
          <div className="user-address-details-container">
            <div className="user-address-details-grid">
              {paginatedAddresses.map((addr) => {
                const isSelected = selectedAddressId === addr.id;
                return (
                  <div
                    key={addr.id}
                    onClick={() => selectSavedAddress(addr)}
                    className={`user-address-details-card${isSelected ? " user-address-details-card--selected" : ""}`}
                  >
                    <div className="user-address-details-card-header">
                      <span className={`user-address-details-badge${isSelected ? " user-address-details-badge--active" : ""}`}>
                        {isSelected ? `✓ ${t(fieldLabels.selected)}` : t("COMMON_SELECT")}
                      </span>
                    </div>
                    <div className="user-address-details-card-body">
                      {[
                        { label: t(fieldLabels.houseNo), value: addr.houseNumber },
                        { label: t(fieldLabels.houseName), value: addr.houseName },
                        { label: t(fieldLabels.streetName), value: addr.streetName },
                        { label: t(fieldLabels.addressLine1), value: addr.address },
                        { label: t(fieldLabels.addressLine2), value: addr.address2 },
                        { label: t(fieldLabels.city), value: addr.city ? t(addr.city) : "" },
                        { label: t(fieldLabels.locality), value: addr.locality ? t(addr.locality) : "" },
                        { label: t(fieldLabels.ward), value: addr.ward },
                        { label: t(fieldLabels.pincode), value: addr.pinCode },
                        { label: t(fieldLabels.landmark), value: addr.landmark },
                      ]
                        .filter((item) => item.value)
                        .map((item) => (
                          <div key={item.label} className="user-address-details-kv">
                            <span className="user-address-details-kv-label">{item.label}</span>
                            <span className="user-address-details-kv-value">{item.value}</span>
                          </div>
                        ))}
                    </div>
                  </div>
                );
              })}
            </div>
            {totalPages > 1 && (
              <div className="user-address-details-pagination">
                {currentPage > 1 && (
                  <CustomButton
                    text={t("CS_COMMON_PREV")}
                    onClick={() => setCurrentPage((prev) => prev - 1)}
                  />
                )}
                {Array.from({ length: totalPages }, (_, idx) => {
                  const page = idx + 1;
                  return (
                    <CustomButton
                      key={page}
                      text={page}
                      selected={currentPage === page}
                      onClick={() => setCurrentPage(page)}
                    />
                  );
                })}
                {currentPage < totalPages && (
                  <CustomButton
                    text={t("CS_COMMON_NEXT")}
                    onClick={() => setCurrentPage((prev) => prev + 1)}
                  />
                )}
              </div>
            )}
          </div>
        )
      ) : (
        <div className="user-address-details-form">
          {ADDRESS_FIELDS.map((field) => (
            <div key={field.name} className="user-address-details-field">
              <CardLabel className="user-address-details-label">
                {t(fieldLabels[field.name])}{" "}
                {fieldRequired[field.name] && <span className="check-page-link-button">*</span>}
              </CardLabel>
              {renderField(field)}
            </div>
          ))}
        </div>
      )}
    </FormStep>
  );
};

export default UserAddressDetails;
