import React, { useState, useEffect, useMemo } from "react";
import {
  FormStep,
  TextInput,
  CardLabel,
  CardSectionHeader,
  SearchIcon,
  Toast,
  Loader,
  SubmitBar,
  StatusTable,
  Row,
  PropertyAddressDetails,
} from "@nudmcdgnpm/digit-ui-react-components";
import {
  getActivePropertyOwners,
  mapPtOwnerToOwnerInfo,
  formatDobDisplay,
  formatOwnerDob,
  formatPropertyAddress,
  buildFloorOptions,
} from "../utils";

const PROPERTY_ID_PATTERN = /^[A-Z]{2}-PT-\d{4}-\d{6}$/;

/**
 * GCPropertyLocDetails Component
 * 
 * Step 1 in the GC Application Wizard:
 * - Enter & Search Property ID (e.g. PG-PT-1013-001138)
 * - Fetch & set ACTIVE property from Property Tax
 * - Show verified Owner & Address details
 * - Auto-fills Step 2 (Applicant Details) and Step 3 (Address Details)
 * - For Inactive/Not Found property:
 *   - Citizen: Warning banner + Apply PT button
 *   - Employee: Only warning banner (no button)
 */
const GCPropertyLocDetails = ({ t, config, onSelect, formData, renewApplication }) => {
  const user = Digit.UserService.getUser().info;
  const initialData = formData?.[config?.key] || formData?.gcpropertylocdetails || {};

  // Lock propertyId once an application is already created or under edit.
  const isEditMode = Boolean(renewApplication?.applicationNo || renewApplication?.propertyId);

  const [propertyId, setPropertyId] = useState(initialData.propertyId || renewApplication?.propertyId || "");
  const [property, setProperty] = useState(initialData.propertyDetails?.propertyId ? initialData.propertyDetails : null);
  const [selectedOwnerIndex, setSelectedOwnerIndex] = useState(
    typeof initialData.selectedOwnerIndex === "number" ? initialData.selectedOwnerIndex : 0
  );
  const [isSearching, setIsSearching] = useState(false);
  const [searchError, setSearchError] = useState(null);
  const [showToast, setShowToast] = useState(null);
  const [existingApplications, setExistingApplications] = useState(initialData.existingApplications);

  const activeOwners = useMemo(() => getActivePropertyOwners(property), [property]);
  const safeOwnerIndex = selectedOwnerIndex >= 0 && selectedOwnerIndex < activeOwners.length ? selectedOwnerIndex : 0;
  const owner = activeOwners[safeOwnerIndex] || null;

  const handlePropertyIdChange = (e) => {
    if (isEditMode) return;
    setPropertyId(e.target.value.toUpperCase());
    setSearchError(null);
  };

  const handleApplyPT = () => {
    window.location.href = "/upyog-ui/citizen/pt/property/new-application";
  };

  const handleSearchClick = async (targetId = propertyId, silent = false) => {
    const formattedPropertyId = String(targetId || "").trim().toUpperCase();

    if (!formattedPropertyId) {
      if (!silent) setShowToast({ error: true, label: t("GC_ENTER_PROPERTY_ID_PROMPT") });
      return;
    }

    if (!PROPERTY_ID_PATTERN.test(formattedPropertyId)) {
      if (!silent) setShowToast({ error: true, label: t("GC_PROPERTY_ID_ERROR_MESSAGE") });
      return;
    }

    setPropertyId(formattedPropertyId);
    setIsSearching(true);
    setSearchError(null);
    setExistingApplications([]);

    try {
      const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
      let existingApps = [];

      const gcResponse = await Digit.GCServices.search({
        tenantId,
        data: {
          searchCriteria: {
            tenantId,
            propertyId: [formattedPropertyId],
          },
        },
      });
      const editingApplicationNos = isEditMode
        ? [
            renewApplication.applicationNo,
            ...renewApplication.childGarbageApplications.map((child) => child.applicationNo),
          ]
        : [];
      existingApps = gcResponse.garbageApplications.filter(
        (app) =>
          app.applicationNo &&
          app.status !== "REJECTED" &&
          app.connectionStatus !== "PERMANENTLY_DISCONNECTED" &&
          !editingApplicationNos.includes(app.applicationNo)
      );

      const ptResponse = await Digit.PTService.search({
        tenantId,
        filters: { propertyIds: formattedPropertyId },
      });

      const prop = ptResponse?.Properties?.[0];

      if (!prop) {
        setSearchError("NOT_FOUND");
        setProperty(null);
        if (!silent) setShowToast({ error: true, label: t("GC_PROPERTY_NOT_FOUND_TITLE") });
        return;
      }

      if (prop.status && prop.status !== "ACTIVE") {
        setSearchError("INACTIVE");
        setProperty(null);
        if (!silent) setShowToast({ warning: true, label: t("GC_PROPERTY_INACTIVE_TITLE") });
        return;
      }

      const floorCount =
        Number(prop.noOfFloors) ||
        (Array.isArray(prop.units) && prop.units.length > 0
          ? Math.max(1, Math.max(...prop.units.map((unit) => Number(unit.floorNo))) + 1)
          : 1);
      const hasMultipleGroundUnits = floorCount === 1 && Array.isArray(prop.units) && prop.units.length > 1;
      const allFloors = buildFloorOptions(floorCount, t, { hasMultipleGroundUnits }).map((floor) => floor.code);
      const occupiedFloors = existingApps
        .filter((app) => app.floorNo)
        .flatMap((app) => app.floorNo.split(",").map((floor) => floor.trim()));
      const vacantFloors = allFloors.filter((floor) => !occupiedFloors.includes(floor));
      if (!isEditMode && existingApps.length > 0 && vacantFloors.length === 0) {
        setSearchError("ALREADY_EXISTS");
        setProperty(null);
        if (!silent) {
          setShowToast({
            error: true,
            label: t("GC_PROPERTY_APPLICATION_ALREADY_EXISTS"),
          });
        }
        return;
      }

      const resolvedOwners = getActivePropertyOwners(prop);
      const matchedIdx = resolvedOwners.findIndex(
        (o) =>
          (user?.uuid && o?.uuid && o.uuid === user.uuid) ||
          (user?.mobileNumber && o?.mobileNumber && String(o.mobileNumber) === String(user.mobileNumber))
      );
      setExistingApplications(existingApps);
      setProperty(prop);
      setSelectedOwnerIndex(matchedIdx >= 0 ? matchedIdx : 0);
      if (!silent) setShowToast({ warning: false, label: t("GC_PROPERTY_VERIFIED_SUCCESS") });
    } catch (err) {
      console.error("Property fetch error:", err);
      setSearchError("NOT_FOUND");
      setProperty(null);
      if (!silent) setShowToast({ error: true, label: t("GC_PROPERTY_SEARCH_FAILED") });
    } finally {
      setIsSearching(false);
    }
  };

  useEffect(() => {
    if (isEditMode && propertyId && !searchError && !isSearching) {
      handleSearchClick(propertyId, true);
    }
  }, [isEditMode, propertyId]);

  useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => setShowToast(null), 3000);
      return () => clearTimeout(timer);
    }
  }, [showToast]);

  const address = property?.address || {};
  const localityName = address.locality?.name || "";
  const fullAddress = useMemo(() => formatPropertyAddress(address, t), [address, t]);
  const detectedFloorCount = useMemo(
    () =>
      Number(property?.noOfFloors) ||
      (Array.isArray(property?.units) && property.units.length > 0
        ? Math.max(1, Math.max(...property.units.map((u) => Number(u.floorNo) || 0)) + 1)
        : 1),
    [property]
  );

  const goNext = () => {
    if (user?.type !== "EMPLOYEE") {
      const loginName = String(user?.name || "").trim().toLowerCase();
      const ownerName = String(owner?.name || "").trim().toLowerCase();
      const loginMobile = String(user?.mobileNumber || "").trim();
      const ownerMobile = String(owner?.mobileNumber || "").trim();
      const loginDob = formatOwnerDob(user?.dob);
      const ownerDob = formatOwnerDob(owner?.dob || owner?.dateOfBirth);
      if (
        !loginName ||
        !ownerName ||
        loginName !== ownerName ||
        !loginMobile ||
        !ownerMobile ||
        loginMobile !== ownerMobile 
        // ||
        // !loginDob ||
        // !ownerDob ||
        // loginDob !== ownerDob
      ) {
        setShowToast({
          error: true,
          label: t("GC_PROPERTY_OWNER_DETAILS_MISMATCH"),
        });
        return;
      }
    }

    const ownersInfo = activeOwners.map((o, idx) => ({
      ...mapPtOwnerToOwnerInfo(o),
      isPrimary: idx === safeOwnerIndex,
    }));
    const payload = {
      propertyId: property.propertyId,
      propertyDetails: property,
      existingApplications,
      ownershipCategory: property?.ownershipCategory || "",
      selectedOwnerIndex: safeOwnerIndex,
      ownerInfo: mapPtOwnerToOwnerInfo(owner),
      ownersInfo,
      detectedFloorCount,
      fullAddress,
      houseNo: address.doorNo || "",
      doorNo: address.doorNo || "",
      streetName: address.street || "",
      street: address.street || "",
      houseName: address.buildingName || "",
      buildingName: address.buildingName || "",
      landmark: address.landmark || "",
      city: address.city || "",
      cityName: address.city || "",
      locality: {
        code: address.locality?.code || "",
        name: localityName,
        label: localityName,
        i18nKey: address.locality?.code || "",
      },
      pincode: address.pincode || "",
      addressline1: fullAddress,
      addressline2: localityName,
      addressType: "PERMANENT",
    };

    onSelect(config.key, payload, false);
  };

  const onSkip = () => onSelect();

  const isFormValid = propertyId && !searchError && property && owner;

  return (
    <React.Fragment>
      <FormStep
        config={config}
        onSelect={goNext}
        onSkip={onSkip}
        t={t}
        isDisabled={!isFormValid}
      >
        <div className="gc-wrapper">

          <CardLabel>{`${t("GC_PROPERTY_NO")}`}</CardLabel>
          <div className={`gc-property-search-wrapper ${user?.type === "EMPLOYEE" ? "employee" : ""}`}>
            <TextInput
              t={t}
              type={"text"}
              isMandatory={true}
              name="propertyId"
              value={propertyId}
              placeholder={t("GC_ENTER_PROPERTY_ID_PLACEHOLDER")}
              onChange={handlePropertyIdChange}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  handleSearchClick();
                }
              }}
              disable={isEditMode}
              readOnly={isEditMode}
            />
            <div
              onClick={() => handleSearchClick()}
              className="gc-property-search-btn"
              title={t("ES_COMMON_SEARCH")}
            >
              {isSearching ? <Loader inline /> : <SearchIcon />}
            </div>
          </div>

          {/* Property Not Found or Inactive Alert Banner */}
          {searchError && (
            <div className={`gc-pt-warning-banner ${user?.type === "EMPLOYEE" ? "employee" : ""}`}>
              <div className="gc-pt-warning-title">
                <span className="gc-warning-icon">⚠️</span>
                <span>
                  {searchError === "INACTIVE"
                    ? t("GC_PROPERTY_INACTIVE_BANNER")
                    : searchError === "ALREADY_EXISTS"
                    ? t("GC_PROPERTY_APPLICATION_ALREADY_EXISTS")
                    : t("GC_PROPERTY_NOT_FOUND_BANNER")}
                </span>
              </div>
              {searchError !== "ALREADY_EXISTS" && (
                <p className="gc-pt-warning-desc">
                  {t("GC_APPLY_PT_GUIDANCE")}
                </p>
              )}
              {user?.type !== "EMPLOYEE" && searchError !== "ALREADY_EXISTS" && (
                <div className="gc-pt-apply-btn-wrapper">
                  <SubmitBar
                    label={t("GC_APPLY_FOR_PROPERTY_IN_PT")}
                    onSubmit={handleApplyPT}
                  />
                </div>
              )}
            </div>
          )}

          {/* Verified Property, Owner & Address Details Card */}
          {property && owner && (
            <div className={`gc-owner-details-card ${user?.type === "EMPLOYEE" ? "employee" : ""}`}>
              <div className="gc-verified-header-row">
                <div className="gc-verified-title-group">
                  <span className="gc-verified-tick">✓</span>
                  <span className="gc-verified-title-text">
                    {t("GC_PT_VERIFIED_PROPERTY_DETAILS")}
                  </span>
                </div>
                <span className="gc-verified-badge">
                  {t("GC_DETECTED_FLOORS")}: {detectedFloorCount}
                </span>
              </div>

              {/* Owner Details Section (supports single and multiple owners) */}
              <div className="gc-owner-section">
                <div className="gc-multi-owner-header-row">
                  <CardSectionHeader className="gc-section-header">
                    {t("GC_OWNER_DETAILS")}
                  </CardSectionHeader>
                  {activeOwners.length > 1 && (
                    <span className="gc-multi-owner-count-badge">
                      {t("GC_MULTIPLE_OWNERS")}: {activeOwners.length}
                    </span>
                  )}
                </div>

                {activeOwners.map((ownerItem, oIdx) => {
                  const isSelected = oIdx === safeOwnerIndex;
                  const dobDisplay = formatDobDisplay(ownerItem?.dob || ownerItem?.dateOfBirth);
                  return (
                    <div
                      key={ownerItem?.ownerInfoUuid || oIdx}
                      className={activeOwners.length > 1 ? `gc-multi-owner-card ${isSelected ? "selected" : ""}` : ""}
                      onClick={activeOwners.length > 1 ? () => setSelectedOwnerIndex(oIdx) : undefined}
                      role={activeOwners.length > 1 ? "button" : undefined}
                      tabIndex={activeOwners.length > 1 ? 0 : undefined}
                      onKeyDown={
                        activeOwners.length > 1
                          ? (e) => {
                              if (e.key === "Enter" || e.key === " ") {
                                e.preventDefault();
                                setSelectedOwnerIndex(oIdx);
                              }
                            }
                          : undefined
                      }
                    >
                      {activeOwners.length > 1 && (
                        <div className="gc-multi-owner-card-bar">
                          <span className="gc-multi-owner-label">
                            {`${t("GC_OWNER")} ${oIdx + 1} - ${ownerItem?.name || t("CS_NA")}`}
                          </span>
                          <span className={`gc-multi-owner-select-pill ${isSelected ? "selected" : ""}`}>
                            {isSelected
                              ? `✓ ${t("GC_PRIMARY_OWNER")}`
                              : t("GC_SELECT_PRIMARY_OWNER")}
                          </span>
                        </div>
                      )}
                      <StatusTable>
                        <Row label={t("GC_OWNER_NAME")} text={ownerItem?.name || t("CS_NA")} />
                        <Row label={t("GC_MOBILE_NUMBER")} text={ownerItem?.mobileNumber || t("CS_NA")} />
                        {ownerItem?.altContactNumber && (
                          <Row label={t("GC_ALT_MOBILE_NUMBER")} text={ownerItem.altContactNumber} />
                        )}
                        <Row label={t("GC_EMAIL")} text={ownerItem?.emailId || t("CS_NA")} />
                        <Row label={t("GC_GENDER")} text={ownerItem?.gender ? t(`COMMON_GENDER_${ownerItem.gender}`) : t("CS_NA")} />
                        <Row label={t("GC_DOB")} text={dobDisplay || t("CS_NA")} />
                        <Row label={t("GC_GUARDIAN_NAME")} text={ownerItem?.fatherOrHusbandName || t("CS_NA")} />
                        <Row label={t("GC_RELATIONSHIP")} text={ownerItem?.relationship ? t(`GC_RELATION_${ownerItem.relationship}`) : t("CS_NA")} />
                      </StatusTable>
                    </div>
                  );
                })}

                <div className="gc-property-address-section">
                  <CardSectionHeader className="gc-section-header">
                    {t("GC_ADDRESS")}
                  </CardSectionHeader>
                  <PropertyAddressDetails
                    t={t}
                    propertyAddress={address}
                    labels={{
                      doorNo: "GC_DOOR_NO",
                      buildingName: "GC_BUILDING_NAME",
                      street: "GC_STREET_NAME",
                      locality: "GC_LOCALITY",
                      landmark: "GC_LANDMARK",
                      city: "GC_CITY",
                      pincode: "GC_PINCODE",
                    }}
                  />
                </div>
              </div>
            </div>
          )}
        </div>
      </FormStep>

      {showToast && (
        <Toast
          error={showToast.error}
          warning={showToast.warning}
          label={showToast.label}
          onClose={() => setShowToast(null)}
        />
      )}
    </React.Fragment>
  );
};

export default GCPropertyLocDetails;
