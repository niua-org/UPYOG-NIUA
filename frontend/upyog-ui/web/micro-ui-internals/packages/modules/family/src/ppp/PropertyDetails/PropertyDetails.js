import React, { useEffect, useMemo, useState } from "react";
import { createPortal } from "react-dom";
import { useSearchParams } from "react-router-dom";
import { Card, CardHeader, CardLabel, CardText, Dropdown, EditIcon, DeleteIcon, Loader, Modal, RadioButtons, SubmitBar, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { formatMasterOptions } from "../../utils";
import { validators } from "../../utils/profileValidators";
import RuralPropertyForm from "./RuralForm";
import UrbanPropertyForm from "./UrbanForm";
import MandatoryFieldsNote from "../../utils/MandatoryFieldsNote";

const getPropertyAddressId = (property) =>
  property?.propertyId || property?.surveyNumber || property?.khasraNumber || "";

const withoutPrimaryAddress = (property) => {
  const cleanProperty = { ...property };
  delete cleanProperty.isPrimaryAddress;
  delete cleanProperty.primaryPropertyId;
  return cleanProperty;
};

const getPropertyOwnerName = (property) =>
  property.ownerName ||
  property.owners
    ?.filter((owner) => owner.status !== "INACTIVE")
    .map((owner) => owner.name)
    .filter(Boolean)
    .join(", ") ||
  "";

const getPropertyAddress = (property) => {
  if (typeof property.propertyAddress === "string") return property.propertyAddress;

  const address = property.address || {};
  return [
    address.doorNo,
    address.street,
    address.locality?.name || address.locality?.area || address.locality?.code,
    address.city?.name || address.city,
    address.pincode,
  ]
    .filter(Boolean)
    .join(", ");
};

/**
 * Collects and manages a family's urban and rural property portfolio.
 *
 *  1. Property Proof
 *  2. Locality Type
 *  3. Rural / Urban Property Details
 *  5. Owner Name
 *  6. Property Address
 * Choosing "No property" while properties exist opens a confirmation; the portfolio and locality
 * type are cleared only after the user confirms.
 *
 * @param {object} props Component props.
 * @param {Function} props.t Translation function.
 * @param {object} props.config Form-step configuration; its key identifies this property's saved value and `autoFetchProperties` enables mobile-number-based suggestions.
 * @param {Function} props.onSelect Completes the step and submits the final property value.
 * @param {Function} [props.onUpdate] Persists partial property changes while the step is active.
 * @param {object} props.formData Form data keyed by step configuration key.
 * @description Shows the count of outstanding mandatory property requirements beside
 * the step's Save & Next action.
 * @returns {JSX.Element} Property portfolio form with add and edit controls.
 */
const PropertyDetails = ({ t, config, onSelect, onUpdate, formData }) => {
  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const stateId = Digit.ULBService.getStateId() || Digit.ULBService.getCurrentTenantId() || "pg";
  const { data: propertyMdms = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [
      { name: "LocalityType" },
      { name: "GramPanchayat" },
      { name: "Village" },
      { name: "Wards" },
      { name: "PropertyDocuments" },
    ],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        const toOptions = (list) => formatMasterOptions(list).filter((option) => option.active !== "false");
        return {
          localityTypeOptions: toOptions(family.LocalityType),
          gramPanchayatOptions: toOptions(family.GramPanchayat),
          villageOptions: toOptions(family.Village),
          wardOptions: toOptions(family.Wards),
          documentTypeOptions: toOptions(family.PropertyDocuments),
        };
      },
    }
  );
  const {
    localityTypeOptions = [],
    gramPanchayatOptions = [],
    villageOptions = [],
    wardOptions = [],
    documentTypeOptions = [],
  } = propertyMdms;

  const initialPortfolio = useMemo(() => {
    let portfolio = [];
    if (Array.isArray(saved.propertiesPortfolio) && saved.propertiesPortfolio.length) {
      portfolio = saved.propertiesPortfolio.map((property) => ({
        ...withoutPrimaryAddress(property),
        ownershipVerified:
          property.ownershipVerified ||
          (!!property.propertyId && !property.fetchedByMobileSearch),
      }));
    } else if (saved.localityType) {
      portfolio = [{
        ...withoutPrimaryAddress(saved),
        ownershipVerified:
          saved.ownershipVerified ||
          (!!saved.propertyId && !saved.fetchedByMobileSearch),
        portfolioId: `property-${Date.now()}`,
      }];
    }

    return portfolio;
  }, [saved.propertiesPortfolio, saved.localityType]);

  const [properties, setProperties] = useState(initialPortfolio);
  const [noProperty, setNoProperty] = useState(saved.noProperty === true);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [showNoPropertyConfirmation, setShowNoPropertyConfirmation] = useState(false);
  const [editingIndex, setEditingIndex] = useState(null);
  const [localityType, setLocalityType] = useState(null);
  const [draft, setDraft] = useState({});
  const [toast, setToast] = useState(null);
  const [isFetchingLinkedProperties, setIsFetchingLinkedProperties] = useState(false);
  const [isSavingProperty, setIsSavingProperty] = useState(false);
  const autoFetchPropertiesEnabled = config?.autoFetchProperties === true;
  const mobileNumber = formData?.profileDetails?.mobileNumber || Digit.UserService.getUser()?.info?.mobileNumber;

  // helper function to show toast
  const showToast = (error, label) => setToast({ error, label, id: Date.now() });

  useEffect(() => {
    setProperties(initialPortfolio);
    setNoProperty(saved.noProperty === true);
  }, [initialPortfolio, saved.noProperty]);


  useEffect(() => {
    if (editingIndex === null || localityType) return;
    const savedLocalityType = properties[editingIndex]?.localityType;
    const selectedLocalityType = localityTypeOptions.find((option) => option.code === savedLocalityType);
    if (selectedLocalityType) setLocalityType(selectedLocalityType);
  }, [editingIndex, localityType, localityTypeOptions, properties]);

  const persistProperties = (nextProperties) => {
    const cleanProperties = nextProperties.map(withoutPrimaryAddress);
    setProperties(cleanProperties);
    onUpdate?.(config.key, {
      propertiesPortfolio: cleanProperties,
      localityType: cleanProperties[0]?.localityType || "",
      noProperty: false,
    });
  };

  const openAddProperty = () => {
    if (isViewMode) return;
    setNoProperty(false);
    onUpdate?.(config.key, { noProperty: false });
    setEditingIndex(null);
    setLocalityType(null);
    setDraft({});
    setDrawerOpen(true);
  };

  const openEditProperty = (index) => {
    if (isViewMode) return;
    const property = properties[index];
    const selectedLocality = localityTypeOptions.find((option) => option.code === property.localityType) || null;
    setEditingIndex(index);
    setLocalityType(selectedLocality);
    setDraft({ ...property });
    setDrawerOpen(true);
  };

  const closeDrawer = () => {
    setDrawerOpen(false);
    setEditingIndex(null);
    setLocalityType(null);
    setDraft({});
  };

  const handleLocalityTypeChange = (value) => {
    setLocalityType(value);
    setDraft((previous) => ({ localityType: value?.code }));
  };

  const updateDraft = (data) => {
    setDraft((previous) => ({ ...previous, ...data }));
  };

  const isUrbanValid = () => {
    const urbanProperties = draft.properties || [];
    const hasValidConsent = urbanProperties.length
      ? urbanProperties.every((property) =>
        property.ownershipVerified ||
        (property.consentToken && Number(property.consentExpiresAt) > Date.now())
      )
      : draft.ownershipVerified ||
        (draft.consentToken && Number(draft.consentExpiresAt) > Date.now());
    return Boolean((draft.propertyId || urbanProperties[0]?.propertyId) && hasValidConsent);
  };

  const isRuralValid = () =>
    draft.gramPanchayat && draft.village && draft.ward && draft.propertyAddress &&
    draft.propertyType && draft.propertyUsage && draft.surveyNumber && draft.ownershipType &&
    draft.documentType && draft.propertyDocument &&
    (draft.ownershipType !== "JOINT" ||
      (draft.ownerName && draft.ownerMobile && !validators.altMobileNumber(draft.ownerMobile)));

  const canSaveProperty =
    localityType?.code === "URBAN" ? isUrbanValid() :
    localityType?.code === "RURAL" ? isRuralValid() : false;

  const saveProperty = async () => {
    if (!canSaveProperty || isSavingProperty) return;

    if (localityType.code === "RURAL") {
      setIsSavingProperty(true);
      try {
        const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
        const response = await Digit.FamilyService.generateRuralPropertyId(tenantId);
        const ruralPropertyId = response?.ruralPropertyId || response?.propertyId || "";
        const savedProperties = [{
          ...draft,
          localityType: "RURAL",
          ruralPropertyId,
          portfolioId: editingIndex !== null
            ? properties[editingIndex].portfolioId
            : `property-${Date.now()}`,
        }];
        const nextProperties = [...properties];
        if (editingIndex !== null) {
          nextProperties.splice(editingIndex, 1, ...savedProperties);
        } else {
          nextProperties.push(...savedProperties);
        }
        persistProperties(nextProperties);
        closeDrawer();
      } catch {
        showToast(true, t("PROFILE_RURAL_PROPERTY_ID_FAILED"));
      } finally {
        setIsSavingProperty(false);
      }
      return;
    }

    // URBAN — existing logic unchanged
    const savedProperties = (() => {
      const urbanProperty = draft.properties?.[0] || draft;
      const propertyId = urbanProperty.propertyId || draft.propertyId;
      const existingIndex = properties.findIndex(
        (property, index) =>
          index !== editingIndex &&
          property.localityType === "URBAN" &&
          property.propertyId?.toLowerCase() === propertyId?.toLowerCase()
      );
      if (existingIndex !== -1) {
        showToast(true, t("PROFILE_PROPERTY_ALREADY_ADDED"));
        return null;
      }
      return [{
        ...urbanProperty,
        localityType: "URBAN",
        propertyId,
        portfolioId: editingIndex !== null
          ? properties[editingIndex].portfolioId
          : `property-${Date.now()}`,
      }];
    })();

    if (!savedProperties) return;
    const nextProperties = [...properties];
    if (editingIndex !== null) {
      nextProperties.splice(editingIndex, 1, ...savedProperties);
    } else {
      nextProperties.push(...savedProperties);
    }
    persistProperties(nextProperties);
    closeDrawer();
  };

  const deleteProperty = (index) => {
    const remainingProperties = properties.filter((_, propertyIndex) => propertyIndex !== index);
    persistProperties(remainingProperties);
  };

  const handlePropertyOwnershipChange = (option) => {
    const selectingNoProperty = option.code === "NO";
    setToast(null);

    if (selectingNoProperty && properties.length > 0) {
      setShowNoPropertyConfirmation(true);
      return;
    }

    setNoProperty(selectingNoProperty);
    onUpdate?.(config.key, selectingNoProperty
      ? { propertiesPortfolio: [], localityType: "", noProperty: true }
      : { noProperty: false });
  };

  const confirmNoProperty = () => {
    setNoProperty(true);
    setProperties([]);
    setShowNoPropertyConfirmation(false);
    onUpdate?.(config.key, {
      propertiesPortfolio: [],
      localityType: "",
      noProperty: true,
    });
  };

  const handleFetchLinkedProperties = async () => {
    setToast(null);

    if (!autoFetchPropertiesEnabled || properties.length || isFetchingLinkedProperties) return;
    if (!mobileNumber) {
      showToast(true, t("PROFILE_PROPERTY_FETCH_MISSING_MOBILE_NUMBER"));
      return;
    }

    setIsFetchingLinkedProperties(true);
    try {
      const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
      const response = await Digit.PTService.search({
        tenantId,
        filters: { mobileNumber, limit: 10 },
      });
      const seenPropertyIds = new Set();
      const linkedProperties = (response?.Properties || [])
        .filter((property) => property?.propertyId)
        .filter((property) => {
          const propertyId = String(property.propertyId).toLowerCase();
          if (seenPropertyIds.has(propertyId)) return false;
          seenPropertyIds.add(propertyId);
          return true;
        })
        .map((property) => {
          const propertyId = property.propertyId;
          return {
            localityType: "URBAN",
            propertyId,
            tenantId: property.tenantId || tenantId,
            propertyTaxAmount: property.propertyTaxAmount ?? property.taxAmount ?? 0,
            ownerName: getPropertyOwnerName(property),
            propertyAddress: getPropertyAddress(property),
            status: property.status,
            ownershipCategory: property.ownershipCategory || "",
            consentToken: "",
            consentExpiresAt: 0,
            fetchedByMobileSearch: true,
            portfolioId: `linked-property-${propertyId}`,
          };
        });

      if (!linkedProperties.length) {
        showToast(true, t("PROFILE_NO_LINKED_PROPERTIES_FOUND"));
        return;
      }

      persistProperties(linkedProperties);
      showToast(false, t("PROFILE_LINKED_ALL_PROPERTIES_FOUND", { count: linkedProperties.length }));
    } catch (error) {
      console.error("Failed to fetch properties linked to the user's profile:", error);
      showToast(true, t("PROFILE_PROPERTY_FETCH_FAILED"));
    } finally {
      setIsFetchingLinkedProperties(false);
    }
  };

  const getPropertyTitle = (property) => {
    if (property.localityType === "RURAL") {
      return property.ruralPropertyId
        ? `${t("PROFILE_RURAL_PROPERTY_ID")}: ${property.ruralPropertyId}`
        : property.village?.name || property.village;
    }
    return `${t("PROFILE_PROPERTY_ID_LABEL")}: ${property.propertyId}`;
  };

  const getPropertyLocation = (property) => {
    if (property.localityType === "RURAL") {
      const gramPanchayat = property.gramPanchayat?.name || property.gramPanchayat;
      const village = property.village?.name || property.village;
      return [village, gramPanchayat].filter(Boolean).join(", ") || t("PROFILE_RURAL_LOCALITY_FALLBACK");
    }
    return property.propertyAddress || t("PROFILE_URBAN_LOCALITY_FALLBACK");
  };

  const goNext = () => {
    if (noProperty) {
      onSelect(config.key, {
        propertiesPortfolio: [],
        localityType: "",
        noProperty: true,
      }, false);
      return;
    }
    if (!properties.length) return;
    const hasUnexpiredUrbanConsents = properties
      .filter((property) => property.localityType === "URBAN" && !property.fetchedByMobileSearch)
      .every((property) =>
        property.ownershipVerified ||
        (property.consentToken && Number(property.consentExpiresAt) > Date.now())
      );
    if (!hasUnexpiredUrbanConsents) {
      showToast(true, t("PROFILE_PROPERTY_REVERIFY_REQUIRED"));
      return;
    }
    onSelect(config.key, {
      propertiesPortfolio: properties,
      localityType: properties[0].localityType,
      noProperty: false,
    }, false);
  };
  const allUrbanPropertiesVerified = properties
    .filter((property) => property.localityType === "URBAN" && !property.fetchedByMobileSearch)
    .every((property) =>
      property.ownershipVerified ||
      (property.consentToken && Number(property.consentExpiresAt) > Date.now())
    );
  const canProceed = noProperty || (
    properties.length > 0 &&
    allUrbanPropertiesVerified
  );
  const mandatoryFieldsRemaining = noProperty
    ? 0
    : properties.length === 0
      ? 1
      : properties.filter((property) =>
          property.localityType === "URBAN" &&
          !property.fetchedByMobileSearch &&
          !property.ownershipVerified &&
          (!property.consentToken || Number(property.consentExpiresAt) <= Date.now())
        ).length;
  const propertyOwnershipOptions = [
    { code: "YES", name: t("PROFILE_PROPERTY_OWNED_YES") },
    { code: "NO", name: t("PROFILE_PROPERTY_OWNED_NO") },
  ];

  return (
    <React.Fragment>
      <Card className="property-details-container">
        <CardHeader>{t("ES_TITILE_PROPERTY_DETAILS")}</CardHeader>
        <p>{t("PROFILE_PROPERTY_PORTFOLIO_SUBTITLE")}</p>

        <div className="property-details-ownership-question">
          <CardLabel>{t("PROFILE_DO_YOU_OWN_PROPERTY")}</CardLabel>
          <RadioButtons name="ppp-property-ownership" options={propertyOwnershipOptions} optionsKey="name"
            selectedOption={propertyOwnershipOptions.find((option) => option.code === (noProperty ? "NO" : "YES"))}
            onSelect={handlePropertyOwnershipChange} disabled={isViewMode} innerStyles={{ display: "flex", alignItems: "center" }}
          />
        </div>

        {!isViewMode && !noProperty && (
          <>
            <div className="property-details-action-row">
              {autoFetchPropertiesEnabled && properties.length === 0 && (
                <div className="property-details-fetch-consent">
                  <button
                    type="button"
                    className="property-details-add-btn"
                    onClick={handleFetchLinkedProperties}
                    disabled={isFetchingLinkedProperties}
                  >
                    {t("PROFILE_FETCH_PROPERTIES")}
                  </button>
                  {isFetchingLinkedProperties && <Loader />}
                </div>
              )}
              <button type="button" className="property-details-add-btn" onClick={openAddProperty}>
                {t("PROFILE_ADD_PROPERTY")}
              </button>
            </div>
            {properties.length === 0 && (
              <p className="property-details-service-remark">
                {t("PROFILE_FETCH_PROPERTIES_UPYOG")}
              </p>
            )}
          </>
        )}

        {noProperty ? (
          <div className="property-details-empty-state">{t("PROFILE_NO_PROPERTY_DECLARED")}</div>
        ) : properties.length === 0 ? (
          <div className="property-details-empty-state">
            {t("PROFILE_NO_PROPERTIES_ADDED")}
          </div>
        ) : (
          <div className="profile-property-summary-list property-details-list">
            {properties.map((property, index) => (
              <div className="profile-property-summary-card property-details-summary-card" key={property.portfolioId || index}>
                <div>
                  <div className="property-details-summary-title">
                    {getPropertyTitle(property)}
                  </div>
                  {property.localityType === "URBAN" &&
                    !property.fetchedByMobileSearch &&
                    !property.ownershipVerified &&
                    (!property.consentToken || Number(property.consentExpiresAt) <= Date.now()) && (
                      <div className="property-details-summary-meta" role="alert">
                        {t("PROFILE_PROPERTY_REVERIFY_REQUIRED")}
                      </div>
                    )}
                  <div className="property-details-summary-location">
                    {t("PROFILE_LOCATION_LABEL")}: {getPropertyLocation(property)}
                  </div>
                  <div className="property-details-summary-type">
                    <span>{t("PROFILE_TYPE_LABEL")}:</span>{" "}
                    <span className={property.localityType === "RURAL" ? "property-details-rural-badge" : "property-details-urban-badge"}>
                      {property.localityType === "RURAL" ? t("PROFILE_RURAL") : t("PROFILE_URBAN")}
                    </span>
                  </div>
                  {property.localityType === "RURAL" && property.ownershipType && (
                    <div className="property-details-summary-meta">
                      {t("PROFILE_OWNERSHIP_LABEL")}: {property.ownershipType === "JOINT" ? t("PROFILE_JOINT") : t(property.ownershipType)}
                    </div>
                  )}
                </div>
                {!isViewMode && (
                  <div className="profile-property-summary-actions property-details-card-actions">
                    <button type="button" className="property-details-icon-btn" onClick={() => openEditProperty(index)} aria-label={t("PROFILE_EDIT_PROPERTY_ARIA")}>
                      <EditIcon />
                    </button>
                    <button type="button" className="property-details-icon-btn" onClick={() => deleteProperty(index)} aria-label={t("PROFILE_DELETE_PROPERTY_ARIA")}>
                      <DeleteIcon fill="#D4353A" />
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}

        <div className="property-details-save-next-wrap">
          <SubmitBar label={t(isViewMode ? "COMMON_NEXT" : (config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT"))}
            onSubmit={goNext} disabled={!isViewMode && !canProceed} />
          {!isViewMode && <MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />}
        </div>
      </Card>

      {toast && (<Toast key={toast.id} error={toast.error} label={toast.label} duration={5000} onClose={() => setToast(null)} />)}
      {showNoPropertyConfirmation && (
        <Modal
          popupStyles={{ width: "420px", maxWidth: "90vw", height: "250px" }}
          headerBarMain={<h1 className="heading-m">{t("CS_ACTION_REQUIRED")}</h1>}
          actionCancelLabel={t("CS_COMMON_NO")}
          actionCancelOnSubmit={() => setShowNoPropertyConfirmation(false)}
          actionSaveLabel={t("CS_COMMON_YES")}
          actionSaveOnSubmit={confirmNoProperty}
        >
          <div className="confirmation_box">
            <CardText>{t("PROFILE_NO_PROPERTY_CONFIRMATION")}</CardText>
          </div>
        </Modal>
      )}
      {drawerOpen && createPortal(
        <div className="profile-citizen">
          <div className="property-details-drawer-overlay" role="dialog" aria-modal="true" aria-label={t("PROFILE_ADD_PROPERTY_DRAWER_ARIA")}>
            <div className="profile-property-drawer property-details-drawer">
              <div className="property-details-drawer-header">
                <h2 style={{ margin: 0 }}>{editingIndex !== null ? t("PROFILE_EDIT_PROPERTY") : t("PROFILE_ADD_PROPERTY")}</h2>
                <button type="button" className="property-details-drawer-close-btn" onClick={closeDrawer} aria-label={t("PROFILE_CLOSE_DRAWER_ARIA")}>×</button>
              </div>

              <div className="profile-property-drawer-body property-details-drawer-body">
                <CardLabel>{t("PROFILE_LOCALITY_TYPE")} <span className="astericColor">*</span></CardLabel>
                <Dropdown selected={localityType} select={handleLocalityTypeChange} option={localityTypeOptions}
                  optionKey="name" placeholder={t("PROFILE_LOCALITY_TYPE_PLACEHOLDER")} />
                {localityType?.code === "URBAN" && (
                  <UrbanPropertyForm t={t} data={draft} onChange={updateDraft}
                    existingPropertyIds={properties
                      .filter((property, index) => index !== editingIndex && property.localityType === "URBAN")
                      .map((property) => property.propertyId)}
                  />
                )}
                {localityType?.code === "RURAL" && (
                  <RuralPropertyForm
                    t={t}
                    data={draft}
                    onChange={updateDraft}
                    gramPanchayatOptions={gramPanchayatOptions}
                    villageOptions={villageOptions}
                    wardOptions={wardOptions}
                    documentTypeOptions={documentTypeOptions}
                  />
                )}
              </div>

              <div className="profile-property-drawer-footer property-details-drawer-footer">
                <button type="button" className="property-details-drawer-cancel-btn" onClick={closeDrawer}>
                  {t("CORE_COMMON_CANCEL")}
                </button>
                <SubmitBar label={isSavingProperty ? t("PROFILE_SAVING") : t("PROFILE_SAVE_PROPERTY")} onSubmit={saveProperty} disabled={!canSaveProperty || isSavingProperty} />
              </div>
            </div>
          </div>
        </div>,
        document.body
      )}
    </React.Fragment>
  );
};

export default PropertyDetails;