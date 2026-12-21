import React, { useEffect, useState} from "react";
import { FormStep, TextInput, CardLabel,CardSubHeader, Dropdown, TextArea,Card, SubmitBar, Loader, LinkButton } from "@nudmcdgnpm/digit-ui-react-components";
import { useLocation } from "react-router-dom";
import { useForm, Controller } from "react-hook-form";
import Timeline from "../components/ADSTimeline";
import ADSCartAndCancellationPolicyDetails from "../components/ADSCartAndCancellationPolicyDetails";
import { TimerValues } from "../components/TimerValues";

/*
 * ADSAddress component for capturing address details.
 * Integrates with hooks for fetching cities and localities.
 */

const ADSAddress = ({
  t,
  config,
  onSelect,
  userType,
  formData,
  value = formData.adslist
}) => {
  const {
    pathname: url
  } = useLocation();
  let index = window.location.href.charAt(window.location.href.length - 1);
  const allCities = Digit.Hooks.ads.useTenants();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const {
    pathname
  } = useLocation();
  let validation = {};
  const user = Digit.UserService.getUser().info;
  const mutation = Digit.Hooks.ads.useADSCreateAPI();
  const [pincode, setPincode] = useState(formData.address && formData.address[index] && formData.address[index].pincode || formData?.address?.pincode || value?.existingDataSet?.address?.pincode || "");
  const [city, setCity] = useState(formData.address && formData.address[index] && formData.address[index].city || formData?.address?.city || value?.existingDataSet?.address?.city || value?.existingDataSet?.address?.cityValue || "");
  const [locality, setLocality] = useState(formData.address && formData.address[index] && formData.address[index].locality || formData?.address?.locality || value?.existingDataSet?.address?.locality || value?.existingDataSet?.address?.locality || "");
  const [streetName, setStreetName] = useState(formData.address && formData.address[index] && formData.address[index].streetName || formData?.address?.streetName || value?.existingDataSet?.address?.streetName || "");
  const [houseNo, setHouseNo] = useState(formData.address && formData.address[index] && formData.address[index].houseNo || formData?.address?.houseNo || value?.existingDataSet?.address?.houseNo || "");
  const [landmark, setLandmark] = useState(formData.address && formData.address[index] && formData.address[index].landmark || formData?.address?.landmark || value?.existingDataSet?.address?.landmark || "");
  const [houseName, setHouseName] = useState(formData.address && formData.address[index] && formData.address[index].houseName || formData?.address?.houseName || value?.existingDataSet?.address?.houseName || "");
  const [addressline1, setAddressline1] = useState(formData.address && formData.address[index] && formData.address[index].addressline1 || formData?.address?.addressline1 || value?.existingDataSet?.address?.addressline1 || "");
  const [addressline2, setAddressline2] = useState(formData.address && formData.address[index] && formData.address[index].addressline2 || formData?.address?.addressline2 || value?.existingDataSet?.address?.addressline2 || "");
  const [ward, setWard] = useState(formData.address && formData.address[index] && formData.address[index].ward || formData?.address?.ward || value?.existingDataSet?.address?.ward || "");
  const [selectedAddressId, setSelectedAddressId] = useState(formData?.address?.addressId || null);
  const [savedAddresses, setSavedAddresses] = useState([]);
  const [isLoadingAddresses, setIsLoadingAddresses] = useState(false);
  const [showAddForm, setShowAddForm] = useState(false);
  const [visibleCount, setVisibleCount] = useState(6);

  const targetUserUuid = formData?.applicant?.userUuid || user?.uuid;
  useEffect(() => {
    const fetchSavedAddresses = async () => {
      if (!targetUserUuid) return;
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
        const addresses = response?.user?.[0]?.addresses || [];
        const activeAddresses = addresses.filter((addr) => addr && addr.status !== "inactive");
        setSavedAddresses(activeAddresses);
        if (activeAddresses.length === 0) {
          setSelectedAddressId(null);
          setShowAddForm(true);
        }
      } catch (err) {
        setSavedAddresses([]);
        setSelectedAddressId(null);
        setShowAddForm(true);
      } finally {
        setIsLoadingAddresses(false);
      }
    };
    fetchSavedAddresses();
  }, [targetUserUuid]);
  const {
    data: fetchedLocalities,
    isLoading: isLoadingLocalities
  } = Digit.Hooks.useBoundaryLocalities(city?.code, "revenue", {
    enabled: !!city
  }, t);

  // Fixing the locality data coming from the useboundarylocalities hook
  let structuredLocality = [];
  fetchedLocalities && fetchedLocalities.map((local, index) => {
    structuredLocality.push({
      i18nKey: local.i18nkey,
      code: local.code,
      label: local.label,
      area: local.area,
      boundaryNum: local.boundaryNum
    });
  });
  const setAddressPincode = e => {
    // Get the input value and remove any non-digit characters using a regex
    const newPincode = e.target.value.replace(/\D/g, '').slice(0, 6); // Remove non-digits and truncate to 6 characters
    setPincode(newPincode);
  };
  const setApplicantStreetName = e => {
    setStreetName(e.target.value);
  };
  const setApplicantHouseNo = e => {
    setHouseNo(e.target.value);
  };
  const setApplicantLandmark = e => {
    setLandmark(e.target.value);
  };
  const sethouseName = e => {
    setHouseName(e.target.value);
  };
  const setaddressline1 = e => {
    setAddressline1(e.target.value);
  };
  const setaddressline2 = e => {
    setAddressline2(e.target.value);
  };
  const setApplicantWard = e => {
    setWard(e.target.value);
  };
  const selectSavedAddress = (addr) => {
    const matchedCity =
      allCities?.find((c) => c?.city?.code === addr?.city) || {
        code: addr?.city,
        i18nKey: addr?.city,
        city: { code: addr?.city, name: addr?.city },
      };
    setSelectedAddressId(addr?.id || null);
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

  const handleOpenAddAddress = () => {
    setSelectedAddressId(null);
    setShowAddForm(true);
  };

  const goNext = () => {
    let cartDetails = value?.cartDetails?.map((slot) => {
      return {
        addType:slot.addTypeCode,
        faceArea:slot.faceAreaCode,
        location:slot.locationCode,
        nightLight:slot.nightLight==="Yes"? true : false,
        bookingDate:slot.bookingDate,
        bookingFromTime: "06:00",
        bookingToTime: "05:59",
        status: "BOOKING_CREATED"
      };
    });
    // Create the formdata object
    const formdata = {
      bookingApplication: {
        tenantId: tenantId,
        draftId: formData?.applicant?.draftId,
        userUuid: formData?.applicant?.userUuid || user?.uuid,
        addressId: selectedAddressId,
        alternateMobileNo: formData?.applicant?.alternateNumber,
        ...(selectedAddressId
          ? {}
          : {
              addressdetails: {
                pincode: pincode,
                cityCode: city?.city?.code,
                localityCode: locality?.code,
                ward: ward,
                streetName: streetName,
                addressLine1: addressline1,
                addressLine2: addressline2,
                houseNo: houseNo,
                houseName: houseName,
                landmark: landmark,
              },
            }),
        cartDetails: cartDetails,
        bookingStatus: "BOOKING_CREATED"
      },
      isDraftApplication: true
    };
    // Trigger the mutation
    mutation.mutate(formdata);
    let applicantData = formData.address && formData.address[index];
    let applicantStep = {
      ...applicantData,
      addressId: selectedAddressId,
      pincode,
      city,
      locality,
      ward,
      streetName,
      houseNo,
      landmark,
      houseName,
      addressline1,
      addressline2
    };
    onSelect(config.key, {
      ...formData[config.key],
      ...applicantStep
    }, false, index);
  };
  const {
    control
  } = useForm();
  const onSkip = () => onSelect();
  return <React.Fragment>
    {window.location.href.includes("/citizen") ? <Timeline currentStep={2} /> : null}
    <Card>
      <div className="ads-address-relative">
        <CardSubHeader className="ads-address-absolute">
          <TimerValues timerValues={value?.existingDataSet?.timervalue?.timervalue} SlotSearchData={value?.cartDetails} draftId={value?.existingDataSet?.draftId} />
        </CardSubHeader>
        <ADSCartAndCancellationPolicyDetails />
      </div>
    </Card>
    {!showAddForm ? (
      <FormStep config={config} onSelect={goNext} onSkip={onSkip} t={t} isDisabled={!selectedAddressId}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "16px" }}>
          <CardSubHeader style={{ margin: 0 }}>{t("ADS_SAVED_ADDRESSES")}</CardSubHeader>
          <SubmitBar label={t("ADS_ADD_ADDRESS")} onSubmit={handleOpenAddAddress} />
        </div>
        {isLoadingAddresses ? (
          <Loader />
        ) : savedAddresses.length === 0 ? (
          <p>{t("ADS_NO_SAVED_ADDRESS_FOUND")}</p>
        ) : (
          <div className="pt-citizen-my-properties-container" style={{ padding: 0 }}>
            <div className="pt-citizen-properties-grid">
              {savedAddresses.slice(0, visibleCount).map((addr) => {
                const isSelected = selectedAddressId === addr.id;
                return (
                  <div
                    key={addr.id}
                    onClick={() => selectSavedAddress(addr)}
                    className="pt-citizen-prop-card"
                    style={{
                      cursor: "pointer",
                      ...(isSelected ? { borderColor: "#f47738", backgroundColor: "#fff8f4" } : {}),
                    }}
                  >
                    <div className="pt-citizen-prop-card-header">
                      <div className="pt-citizen-prop-card-id-wrap">
                        <div className="pt-citizen-prop-id-block">
                          <span className="pt-citizen-prop-id-value">
                            {[addr.houseNumber, addr.houseName, addr.streetName].filter(Boolean).join(", ")}
                          </span>
                        </div>
                      </div>
                      {isSelected && (
                        <div className="pt-citizen-prop-header-right">
                          <span className="pt-citizen-prop-status-pill status-active">
                            {t("ADS_SELECTED") || "SELECTED"}
                          </span>
                        </div>
                      )}
                    </div>
                    <div className="pt-citizen-prop-card-body">
                      <div className="pt-citizen-prop-info-grid">
                        <div className="pt-citizen-prop-info-item">
                          <span className="pt-citizen-prop-info-label">
                            {[addr.address, addr.address2, addr.landmark].filter(Boolean).join(", ")}
                          </span>
                        </div>
                        <div className="pt-citizen-prop-info-item">
                          <span className="pt-citizen-prop-info-label">
                            {[addr.locality ? t(addr.locality) : "", addr.ward, addr.city ? t(addr.city) : "", addr.pinCode].filter(Boolean).join(", ")}
                          </span>
                        </div>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
            {savedAddresses.length > visibleCount && (
              <div className="pt-citizen-properties-footer-card">
                <div className="pt-citizen-load-more-wrap">
                  <button
                    type="button"
                    className="pt-citizen-load-more-btn"
                    onClick={() => setVisibleCount((prev) => prev + 6)}
                  >
                    {t("Load More?")}
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </FormStep>
    ) : (
    <FormStep config={config} onSelect={goNext} onSkip={onSkip} t={t} isDisabled={!pincode || !city || !streetName || !houseNo || !landmark || !locality || !addressline1}>
      {savedAddresses.length > 0 && (
        <div style={{ marginBottom: "12px" }}>
          <LinkButton label={t("CS_COMMON_BACK")} onClick={() => setShowAddForm(false)} />
        </div>
      )}
      <div>
        <CardLabel>{`${t("ADS_HOUSE_NO")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="houseNo" value={houseNo} placeholder={"Enter House No"} onChange={setApplicantHouseNo} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={true} {...validation = {
          isRequired: true,
          pattern: "^[a-zA-Z0-9 ,\\-]+$",
          type: "text",
          title: t("ADS_HOUSE_NO_ERROR_MESSAGE")
        }} />


        <CardLabel>{`${t("ADS_HOUSE_NAME")}`}</CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="houseName" value={houseName} placeholder={"Enter House Name"} onChange={sethouseName} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={false} />

        <CardLabel>{`${t("ADS_STREET_NAME")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="streetName" value={streetName} placeholder={"Enter Street Name"} onChange={setApplicantStreetName} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={true} {...validation = {
          pattern: "^[a-zA-Z0-9 ,\\-]+$",
          type: "text",
          title: t("ADS_STREET_NAME_ERROR_MESSAGE")
        }} />

        <CardLabel>{`${t("ADS_ADDRESS_LINE1")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="addressline1" value={addressline1} placeholder={"Enter Address"} onChange={setaddressline1} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={false} />

        <CardLabel>{`${t("ADS_ADDRESS_LINE2")}`}</CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="addressline2" value={addressline2} placeholder={"Enter Address"} onChange={setaddressline2} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={false} />
        <CardLabel>{`${t("ADS_LANDMARK")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextArea t={t} type={"textarea"} isMandatory={false} optionKey="i18nKey" name="landmark" value={landmark} placeholder={"Enter Landmark"} onChange={setApplicantLandmark} ValidationRequired={true} {...validation = {
          isRequired: true,
          pattern: "^[a-zA-Z0-9 ,\\-]+$",
          type: "textarea",
          title: t("ADS_LANDMARK_ERROR_MESSAGE")
        }} className="ads-address-link-half-width" />

        <CardLabel>{`${t("ADS_CITY")}`} <span className="check-page-link-button">*</span></CardLabel>
        <Controller
          control={control}
          name={"city"}
          defaultValue={city}
          rules={{ required: t("CORE_COMMON_REQUIRED_ERRMSG") }}
          render={({ field }) => (
            <Dropdown
              className="form-field"
              selected={city}
              select={setCity}
              option={allCities}
              optionKey="i18nKey"
              t={t}
              placeholder={"Select"}
            />
          )}
        />
        <CardLabel>{`${t("ADS_LOCALITY")}`} <span className="check-page-link-button">*</span></CardLabel>
        <Controller
          control={control}
          name={"locality"}
          defaultValue={locality}
          rules={{ required: t("CORE_COMMON_REQUIRED_ERRMSG") }}
          render={({ field }) => (
            <Dropdown
              className="form-field"
              selected={locality}
              select={setLocality}
              option={structuredLocality}
              optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
              optionKey="i18nKey"
              t={t}
              placeholder={"Select"}
            />
          )}
        />

        <CardLabel>{`${t("ADS_WARD")}`}</CardLabel>
        <TextInput t={t} type={"text"} isMandatory={false} optionKey="i18nKey" name="ward" value={ward} placeholder={"Enter Ward"} onChange={setApplicantWard} className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={false} />

        <CardLabel>{`${t("ADS_ADDRESS_PINCODE")}`} <span className="check-page-link-button">*</span></CardLabel>
        <TextInput t={t} type="text" isMandatory={false} optionKey="i18nKey" name="pincode" value={pincode} onChange={setAddressPincode} placeholder="Enter Pincode" className={user.type === "EMPLOYEE" ? "form-field-width--employee-50" : "form-field-width--citizen-86"} ValidationRequired={true} validation={{
          pattern: "[0-9]{6}",
          type: "text",
          title: t("CHB_ADDRESS_PINCODE_INVALID")
        }} minLength={6} maxLength={6} />


      </div>
    </FormStep>
    )}
  </React.Fragment>;
};
export default ADSAddress;
