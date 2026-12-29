import React, { useEffect, useState} from "react";
import {
  TextInput,
  CardLabel,
  CardSubHeader,
  Dropdown,
  TextArea,
  Loader,
  Modal,
  CloseSvg,
  SubmitBar,
} from "@nudmcdgnpm/digit-ui-react-components";
import ADSSectionForm from "../components/ADSSectionForm";

const CUSTOM_ADDRESS_ID = "__NEW_ADS_ADDRESS__";

const CloseBtn = ({ onClick }) => (
  <div className="icon-bg-secondary" onClick={onClick}>
    <CloseSvg />
  </div>
);

const ADSAddress = ({
  embedded = false,
  t,
  config,
  onSelect,
  formData,
  value = formData.adslist,
}) => {
  const allCities = Digit.Hooks.ads.useTenants();
  const stateId = Digit.ULBService.getStateId();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const user = Digit.UserService.getUser().info;

  const initialAddr = formData?.address || value?.existingDataSet?.address || {};
  const [pincode, setPincode] = useState(initialAddr.pincode || "");
  const [city, setCity] = useState(initialAddr.city || initialAddr.cityValue || "");
  const [locality, setLocality] = useState(initialAddr.locality || "");
  const [streetName, setStreetName] = useState(initialAddr.streetName || "");
  const [houseNo, setHouseNo] = useState(initialAddr.houseNo || "");
  const [landmark, setLandmark] = useState(initialAddr.landmark || "");
  const [houseName, setHouseName] = useState(initialAddr.houseName || "");
  const [addressline1, setAddressline1] = useState(initialAddr.addressline1 || "");
  const [addressline2, setAddressline2] = useState(initialAddr.addressline2 || "");
  const [ward, setWard] = useState(initialAddr.ward || "");

  const [selectedAddressId, setSelectedAddressId] = useState(
    formData?.address?.addressId || (formData?.address && !formData?.address?.addressId && formData?.address?.houseNo ? CUSTOM_ADDRESS_ID : null)
  );
  const [customAddress, setCustomAddress] = useState(() => {
    if (formData?.address && !formData?.address?.addressId && formData?.address?.houseNo) {
      return {
        id: CUSTOM_ADDRESS_ID,
        isCustom: true,
        houseNumber: formData.address.houseNo,
        houseName: formData.address.houseName,
        streetName: formData.address.streetName,
        address: formData.address.addressline1,
        address2: formData.address.addressline2,
        landmark: formData.address.landmark,
        city: formData.address.city?.city?.code || formData.address.city?.code || "",
        locality: formData.address.locality?.code || "",
        ward: formData.address.ward,
        pinCode: formData.address.pincode,
        rawCity: formData.address.city || formData.address.cityValue,
        rawLocality: formData.address.locality,
      };
    }
    return null;
  });
  const [savedAddresses, setSavedAddresses] = useState([]);
  const [isLoadingAddresses, setIsLoadingAddresses] = useState(false);
  const [showAddModal, setShowAddModal] = useState(false);
  const [visibleCount, setVisibleCount] = useState(6);

  const isEmployee = user?.type === "EMPLOYEE";
  const targetUserUuid = formData?.applicant?.userUuid || (!isEmployee ? user?.uuid : null);
  useEffect(() => {
    const fetchSavedAddresses = async () => {
      if (!targetUserUuid) {
        setSavedAddresses([]);
        setSelectedAddressId((prev) => (prev === CUSTOM_ADDRESS_ID ? prev : null));
        return;
      }
      setIsLoadingAddresses(true);
      try {
        const profileTenantId = isEmployee ? (stateId || tenantId) : tenantId;
        const response = await Digit.UserService.userProfileSearch(
          profileTenantId,
          { uuid: targetUserUuid, include: ["ADDRESS"] },
          {}
        );
        const addresses = response?.user?.[0]?.addresses || [];
        const activeAddresses = addresses.filter((addr) => addr && addr.status !== "inactive");
        setSavedAddresses(activeAddresses);
      } catch (err) {
        setSavedAddresses([]);
      } finally {
        setIsLoadingAddresses(false);
      }
    };
    fetchSavedAddresses();
  }, [targetUserUuid, tenantId, stateId, isEmployee]);

  const { data: fetchedLocalities } = Digit.Hooks.useBoundaryLocalities(
    city?.code,
    "revenue",
    { enabled: !!city },
    t
  );

  const structuredLocality = (fetchedLocalities || []).map((local) => ({
    i18nKey: local.i18nkey,
    code: local.code,
    label: local.label,
    area: local.area,
    boundaryNum: local.boundaryNum,
  }));

  const selectSavedAddress = (addr) => {
    if (addr.id === CUSTOM_ADDRESS_ID) {
      setSelectedAddressId(CUSTOM_ADDRESS_ID);
      setHouseNo(addr.houseNumber || "");
      setHouseName(addr.houseName || "");
      setStreetName(addr.streetName || "");
      setAddressline1(addr.address || "");
      setAddressline2(addr.address2 || "");
      setLandmark(addr.landmark || "");
      setCity(addr.rawCity || "");
      setLocality(addr.rawLocality || "");
      setWard(addr.ward || "");
      setPincode(addr.pinCode || "");
      return;
    }
    const matchedCity =
      allCities?.find((c) => c?.city?.code === addr?.city) || {
        code: addr?.city,
        i18nKey: addr?.city,
        city: { code: addr?.city, name: addr?.city },
      };
    const resolvedId = addr?.id ?? addr?.addressId ?? null;
    setSelectedAddressId(resolvedId);
    setHouseNo(addr?.houseNumber || "");
    setHouseName(addr?.houseName || "");
    setStreetName(addr?.streetName || "");
    setAddressline1(addr?.address || "");
    setAddressline2(addr?.address2 || "");
    setLandmark(addr?.landmark || "");
    setCity(matchedCity);
    setLocality(addr?.locality ? { code: addr.locality, i18nKey: addr.locality } : "");
    setWard(addr?.ward || "");
    setPincode(addr?.pinCode || "");
  };

  const handleOpenAddModal = () => {
    if (selectedAddressId && selectedAddressId !== CUSTOM_ADDRESS_ID) {
      setHouseNo("");
      setHouseName("");
      setStreetName("");
      setAddressline1("");
      setAddressline2("");
      setLandmark("");
      setCity("");
      setLocality("");
      setWard("");
      setPincode("");
    }
    setShowAddModal(true);
  };

  const isAddressFormValid = Boolean(
    houseNo &&
      streetName &&
      addressline1 &&
      landmark &&
      city &&
      locality &&
      /^[0-9]{6}$/.test(pincode)
  );

  const handleSavePopupAddress = (e) => {
    e.preventDefault();
    if (!isAddressFormValid) return;
    const newEntry = {
      id: CUSTOM_ADDRESS_ID,
      isCustom: true,
      houseNumber: houseNo,
      houseName,
      streetName,
      address: addressline1,
      address2: addressline2,
      landmark,
      city: city?.city?.name || city?.name || city?.city?.code || "",
      locality: locality?.i18nKey || locality?.code || "",
      ward,
      pinCode: pincode,
      rawCity: city,
      rawLocality: locality,
    };
    setCustomAddress(newEntry);
    setSelectedAddressId(CUSTOM_ADDRESS_ID);
    setShowAddModal(false);
  };

  const allDisplayAddresses = customAddress ? [customAddress, ...savedAddresses] : savedAddresses;
  const hasSavedAddresses = allDisplayAddresses.length > 0;
  const hasSelectedAddress = selectedAddressId !== null && selectedAddressId !== undefined && selectedAddressId !== "";
  const showInlineForm = !isLoadingAddresses && !hasSavedAddresses && (!isEmployee || Boolean(targetUserUuid));

  const goNext = () => {
    const resolvedAddressId = hasSavedAddresses && selectedAddressId !== CUSTOM_ADDRESS_ID ? selectedAddressId : null;
    onSelect(config.key, {
      ...formData[config.key],
      addressId: resolvedAddressId,
      pincode,
      city,
      locality,
      ward,
      streetName,
      houseNo,
      landmark,
      houseName,
      addressline1,
      addressline2,
    });
  };

  const addressFieldsGrid = (
    <div className="ads-detail-fields">
      <div>
        <CardLabel>
          {t("ADS_HOUSE_NO")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <TextInput
          t={t}
          type="text"
          name="houseNo"
          value={houseNo}
          placeholder="Enter House No"
          onChange={(e) => setHouseNo(e.target.value)}
          ValidationRequired={true}
          validation={{
            isRequired: true,
            pattern: "^[a-zA-Z0-9 ,\\-]+$",
            type: "text",
            title: t("ADS_HOUSE_NO_ERROR_MESSAGE"),
          }}
        />
      </div>

      <div>
        <CardLabel>{t("ADS_HOUSE_NAME")}</CardLabel>
        <TextInput
          t={t}
          type="text"
          name="houseName"
          value={houseName}
          placeholder="Enter House Name"
          onChange={(e) => setHouseName(e.target.value)}
        />
      </div>

      <div>
        <CardLabel>
          {t("ADS_STREET_NAME")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <TextInput
          t={t}
          type="text"
          name="streetName"
          value={streetName}
          placeholder="Enter Street Name"
          onChange={(e) => setStreetName(e.target.value)}
          ValidationRequired={true}
          validation={{
            isRequired: true,
            pattern: "^[a-zA-Z0-9 ,\\-]+$",
            type: "text",
            title: t("ADS_STREET_NAME_ERROR_MESSAGE"),
          }}
        />
      </div>

      <div>
        <CardLabel>
          {t("ADS_ADDRESS_LINE1")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <TextInput
          t={t}
          type="text"
          name="addressline1"
          value={addressline1}
          placeholder="Enter Address"
          onChange={(e) => setAddressline1(e.target.value)}
          ValidationRequired={true}
        />
      </div>

      <div>
        <CardLabel>{t("ADS_ADDRESS_LINE2")}</CardLabel>
        <TextInput
          t={t}
          type="text"
          name="addressline2"
          value={addressline2}
          placeholder="Enter Address"
          onChange={(e) => setAddressline2(e.target.value)}
        />
      </div>

      <div>
        <CardLabel>
          {t("ADS_ADDRESS_PINCODE")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <TextInput
          t={t}
          type="text"
          inputMode="numeric"
          name="pincode"
          value={pincode}
          onChange={(e) => setPincode(e.target.value.replace(/\D/g, "").slice(0, 6))}
          placeholder="Enter Pincode"
          ValidationRequired={true}
          validation={{
            pattern: "[0-9]{6}",
            isRequired: true,
            type: "text",
            title: t("CHB_ADDRESS_PINCODE_INVALID"),
          }}
          minLength={6}
          maxLength={6}
        />
      </div>

      <div>
        <CardLabel>
          {t("ADS_CITY")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <Dropdown
          className="form-field"
          selected={city}
          select={(selectedCity) => {
            setCity(selectedCity);
            setLocality("");
          }}
          option={allCities}
          optionKey="i18nKey"
          t={t}
          placeholder="Select"
        />
      </div>

      <div>
        <CardLabel>
          {t("ADS_LOCALITY")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <Dropdown
          className="form-field"
          selected={locality}
          select={setLocality}
          option={structuredLocality}
          optionCardStyles={{ overflowY: "auto", maxHeight: "260px" }}
          optionKey="i18nKey"
          t={t}
          placeholder="Select"
        />
      </div>

      <div>
        <CardLabel>{t("ADS_WARD")}</CardLabel>
        <TextInput
          t={t}
          type="text"
          name="ward"
          value={ward}
          placeholder="Enter Ward"
          onChange={(e) => setWard(e.target.value)}
        />
      </div>

      <div className="ads-flow-wide">
        <CardLabel>
          {t("ADS_LANDMARK")} <span className="check-page-link-button">*</span>
        </CardLabel>
        <TextArea
          t={t}
          type="textarea"
          name="landmark"
          value={landmark}
          placeholder="Enter Landmark"
          onChange={(e) => setLandmark(e.target.value)}
          className="ads-address-textarea"
          ValidationRequired={true}
          validation={{
            isRequired: true,
            pattern: "^[a-zA-Z0-9 ,\\-]+$",
            type: "textarea",
            title: t("ADS_LANDMARK_ERROR_MESSAGE"),
          }}
        />
      </div>
    </div>
  );

  return (
    <React.Fragment>
      <ADSSectionForm
        embedded={embedded}
        config={config}
        onSelect={goNext}
        onSkip={() => onSelect()}
        t={t}
        isDisabled={hasSavedAddresses ? !hasSelectedAddress : !isAddressFormValid || (isEmployee && !targetUserUuid)}
      >
        {hasSavedAddresses && (
          <div className="ads-saved-address-header">
            <div>
              <CardSubHeader style={{ margin: 0 }}>{t("ADS_SAVED_ADDRESSES")}</CardSubHeader>
              <small>{t("ADS_SELECT_SAVED_ADDRESS_HINT", { defaultValue: "Select an address below or add a new one." })}</small>
            </div>
            <SubmitBar label={`+ ${t("ADS_ADD_ADDRESS")}`} className="ads-flow-primary" onSubmit={handleOpenAddModal} />
          </div>
        )}

        {isLoadingAddresses ? (
          <Loader />
        ) : showInlineForm ? (
          addressFieldsGrid
        ) : !hasSavedAddresses ? (
          <p className="ads-flow-notice">
            {t("ADS_VERIFY_CITIZEN_FOR_ADDRESS", {
              defaultValue: "Verify the citizen's mobile number above to load saved addresses or enter a new address.",
            })}
          </p>
        ) : (
          <>
            <div className="ads-saved-address-grid">
              {allDisplayAddresses.slice(0, visibleCount).map((addr, idx) => {
                const addrKey = addr?.id ?? addr?.addressId ?? idx;
                const isSelected = selectedAddressId === addrKey;
                const primaryLine = [addr.houseNumber, addr.houseName, addr.streetName].filter(Boolean).join(", ");
                const secondaryLine = [addr.address, addr.address2, addr.landmark].filter(Boolean).join(", ");
                const areaLine = [addr.locality ? t(addr.locality) : "", addr.ward, addr.city ? t(addr.city) : ""].filter(Boolean).join(", ");
                return (
                  <button
                    type="button"
                    key={addrKey}
                    aria-pressed={isSelected}
                    onClick={() => selectSavedAddress(addr)}
                    className={`ads-saved-address-card${isSelected ? " is-selected" : ""}`}
                  >
                    <div className="ads-saved-address-card-top">
                      <span className="ads-saved-address-title">{primaryLine || t("CS_NA")}</span>
                      <span className="ads-saved-address-radio" aria-hidden="true" />
                    </div>
                    <div className="ads-saved-address-lines">
                      {secondaryLine && <span>{secondaryLine}</span>}
                      {areaLine && <span>{areaLine}</span>}
                    </div>
                    <div className="ads-saved-address-footer">
                      <span>{addr.pinCode ? `${t("ADS_ADDRESS_PINCODE")}: ${addr.pinCode}` : ""}</span>
                      {isSelected && (
                        <span className="ads-saved-address-pill">{t("ADS_SELECTED") || "SELECTED"}</span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
            {allDisplayAddresses.length > visibleCount && (
              <div className="ads-flow-actions" style={{ marginTop: "14px", justifyContent: "center" }}>
                <button
                  type="button"
                  className="ads-flow-secondary"
                  onClick={() => setVisibleCount((prev) => prev + 6)}
                >
                  {t("Load More?")}
                </button>
              </div>
            )}
          </>
        )}
      </ADSSectionForm>

      {showAddModal && (
        <Modal
          headerBarMain={<h1 className="heading-m">{t("ADS_ADD_ADDRESS")}</h1>}
          headerBarEnd={<CloseBtn onClick={() => setShowAddModal(false)} />}
          hideSubmit={true}
          popupStyles={{ overflow: "visible" }}
        >
          <form className="ads-address-modal" onSubmit={handleSavePopupAddress}>
            {addressFieldsGrid}

            <div className="ads-address-modal-actions">
              <button type="button" className="ads-flow-secondary" onClick={() => setShowAddModal(false)}>
                {t("CS_COMMON_CANCEL") || "Cancel"}
              </button>
              <SubmitBar
                submit={true}
                label={t("CS_COMMON_SAVE") || "Save Address"}
                className="ads-flow-primary"
                disabled={!isAddressFormValid}
              />
            </div>
          </form>
        </Modal>
      )}
    </React.Fragment>
  );
};

export default ADSAddress;
