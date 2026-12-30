import React, { useRef } from "react";

const GENDER_OPTIONS = [
  { code: "MALE", name: "MALE", i18nKey: "COMMON_GENDER_MALE" },
  { code: "FEMALE", name: "FEMALE", i18nKey: "COMMON_GENDER_FEMALE" },
  { code: "TRANSGENDER", name: "TRANSGENDER", i18nKey: "COMMON_GENDER_TRANSGENDER" },
];

const RELATION_OPTIONS = [
  { code: "FATHER", name: "FATHER", i18nKey: "COMMON_FATHER" },
  { code: "MOTHER", name: "MOTHER", i18nKey: "COMMON_MOTHER" },
  { code: "HUSBAND", name: "HUSBAND", i18nKey: "COMMON_HUSBAND" },
  { code: "OTHER", name: "OTHER", i18nKey: "COMMON_OTHER" },
];

const codeOf = (value) => (value && typeof value === "object" ? value.code || value.name || "" : value || "");
const today = () => new Date().toISOString().split("T")[0];
import {
  CardLabel,
  CheckBox,
  TextInput,
  Dropdown,
  CardSubHeader,
  LinkButton,
} from "@nudmcdgnpm/digit-ui-react-components";
import { formatOwnerDob } from "../utils";

/**
 * GCTenantDetails Component
 * 
 * Manages dynamic tenant units mapped to detected property floors as per UPYOG GC HLD:
 * - Dynamic addition of tenant units up to detected floors limit
 * - Per-tenant details: Assigned floor, Name, Mobile number (for login & billing), and Email
 */
const GCTenantDetails = ({
  t,
  user,
  tenants = [],
  setTenants,
  detectedFloorCount = 1,
  floorOptions = [],
  ownerFloor = "0",
  occupiedFloors = [],
  setToast,
}) => {
  const isEmployee = user?.type === "EMPLOYEE";
  const tenantsRef = useRef(tenants);
  tenantsRef.current = tenants;
  const updateTenantById = (id, patch) => {
    const next = (tenantsRef.current || []).map((tenant) =>
      tenant.id === id ? { ...tenant, ...patch } : tenant
    );
    tenantsRef.current = next;
    setTenants(next);
    return next;
  };

  const occupiedOwnerFloors = [
    ...new Set([
      ...(ownerFloor && ownerFloor !== "NONE"
        ? String(ownerFloor)
            .split(",")
            .map((s) => s.trim())
            .filter(Boolean)
        : []),
      ...occupiedFloors,
    ]),
  ];

  const selectableFloorOptions =
    occupiedOwnerFloors.length > 0
      ? floorOptions.filter((f) => !occupiedOwnerFloors.includes(String(f.code)))
      : floorOptions;

  const effectiveFloorLimit =
    occupiedOwnerFloors.length > 0
      ? (detectedFloorCount <= 1 ? (selectableFloorOptions.length > 0 ? 1 : 0) : Math.max(0, detectedFloorCount - occupiedOwnerFloors.length))
      : Math.max(1, detectedFloorCount || 1);

  const maxAllowedTenants =
    selectableFloorOptions.length > 0
      ? Math.min(effectiveFloorLimit, selectableFloorOptions.length)
      : effectiveFloorLimit;

  const handleAddTenant = () => {
    if (tenants.length >= maxAllowedTenants) {
      if (setToast) {
        setToast({
          warning: true,
          label: t("GC_MAX_TENANTS_REACHED"),
        });
      }
      return;
    }

    const usedFloors = [
      ...occupiedOwnerFloors,
      ...tenants.map((tn) => String(tn.floorNo)).filter(Boolean),
    ];
    const nextAvailableFloor =
      selectableFloorOptions.find((f) => !usedFloors.includes(String(f.code)))?.code || "";

    setTenants([
      ...tenants,
      {
        id: Date.now().toString(),
        floorNo: nextAvailableFloor,
        name: "",
        mobileNumber: "",
        email: "",
        dateOfBirth: "",
        profileLocked: false,
        existingUser: null,
        consent: null,
        updateConsent: false,
        createConsent: false,
        declinedCreate: false,
      },
    ]);
  };

  const handleAddAllFloors = () => {
    const usedFloors = [
      ...occupiedOwnerFloors,
      ...tenants.map((tn) => String(tn.floorNo)).filter(Boolean),
    ];
    const availableFloorOptions = selectableFloorOptions.filter((f) => !usedFloors.includes(String(f.code)));
    const remainingSlots = Math.max(0, maxAllowedTenants - tenants.length);
    const floorsToAdd = availableFloorOptions.slice(0, remainingSlots);

    if (floorsToAdd.length === 0) return;

    const newTenants = floorsToAdd.map((f, i) => ({
      id: `${Date.now()}-${i}-${Math.random().toString(36).substr(2, 4)}`,
      floorNo: String(f.code),
      name: "",
      mobileNumber: "",
      email: "",
      dateOfBirth: "",
      profileLocked: false,
      existingUser: null,
      consent: null,
      updateConsent: false,
      createConsent: false,
      declinedCreate: false,
    }));

    setTenants([...tenants, ...newTenants]);
  };

  const handleRemoveTenant = (index) => {
    const updated = tenants.filter((_, idx) => idx !== index);
    setTenants(updated);
  };

  const handleTenantFieldChange = (index, field, value) => {
    const updated = [...tenants];
    updated[index] = { ...updated[index], [field]: value };
    setTenants(updated);
    return updated;
  };

  const lookupTenantByMobile = async (tenantId, mobile) => {
    if (!/^[5-9]\d{9}$/.test(mobile)) return;
    try {
      const stateId = Digit.ULBService.getStateId();
      const usersResponse = await Digit.UserService.userProfileSearch(
        stateId,
        { mobileNumber: mobile, include: ["PROFILE", "ADDRESS"] },
        {}
      );
      const current = (tenantsRef.current || []).find((tenant) => tenant.id === tenantId);
      if (!current || current.mobileNumber !== mobile) return;

      const foundUser = usersResponse?.user?.[0];
      if (!foundUser) {
        updateTenantById(tenantId, {
          name: "",
          email: "",
          gender: "",
          dateOfBirth: "",
          guardianName: "",
          relationShipType: "",
          address: "",
          profileLocked: false,
          existingUser: null,
          consent: isEmployee ? null : "create",
          updateConsent: false,
          createConsent: false,
          declinedCreate: false,
        });
        return;
      }

      updateTenantById(tenantId, {
        name: foundUser.name || "",
        email: foundUser.emailId || "",
        gender: codeOf(foundUser.gender),
        dateOfBirth: formatOwnerDob(foundUser.dob),
        guardianName: foundUser.fatherOrHusbandName || "",
        relationShipType: codeOf(foundUser.relationship),
        address: foundUser.permanentAddress || "",
        profileLocked: false,
        existingUser: foundUser,
        consent: null,
        updateConsent: false,
        createConsent: false,
        declinedCreate: false,
      });
    } catch (err) {
      console.error("Tenant user search failed:", err);
    }
  };

  const onUpdateConsentChange = (tenant) => {
    updateTenantById(tenant.id, { updateConsent: !tenant.updateConsent });
  };

  const onCreateConsentChange = (tenant) => {
    updateTenantById(tenant.id, { createConsent: !tenant.createConsent });
  };

  const handleProfileChange = (tenant, field, value) => {
    const nextValue = field === "name" || field === "guardianName" ? value.replace(/[^A-Za-z ]/g, "") : field === "address" ? value : value.trim();
    updateTenantById(tenant.id, {
      [field]: nextValue,
      updateConsent: false,
    });
  };

  return (
    <div className={`gc-tenant-section ${isEmployee ? "employee" : ""}`}>
      <div className="gc-tenant-header-row">
        <div>
          <CardSubHeader className="gc-tenant-header-title">
            {t("GC_TENANT_ADDON_HEADER")}
          </CardSubHeader>
          <p className="gc-tenant-floor-info">
            {t("GC_DETECTED_FLOOR_INFO")}
          </p>
        </div>

        <div className="gc-tenant-actions">
          {tenants.length === 0 && maxAllowedTenants > 1 && (
            <button
              type="button"
              className="gc-tenant-add-btn gc-tenant-add-all-btn"
              onClick={handleAddAllFloors}
            >
              + {t("GC_ADD_ALL_FLOORS_BTN")} ({maxAllowedTenants})
            </button>
          )}
          {tenants.length < maxAllowedTenants && (
            <button
              type="button"
              className="gc-tenant-add-btn"
              onClick={handleAddTenant}
            >
              + {t("GC_ADD_TENANT_BTN")}
            </button>
          )}
        </div>
      </div>

      {tenants.length === 0 && (
        <div className="gc-tenant-empty-box">
          {t("GC_NO_TENANTS_ADDED_MSG")}
        </div>
      )}

      {tenants.map((tenant, idx) => {
        const selectedFloor = floorOptions.find((f) => String(f.code) === String(tenant.floorNo));
        // egov-user /v2/_update: name, mobile, email, dob, gender are non-editable for existing users.
        const lockIdentityFields = Boolean(tenant.existingUser);
        return (
          <div key={tenant.id} className="gc-tenant-card">
            <div className="gc-tenant-card-header">
              <span className="gc-tenant-title">
                {t("GC_TENANT")} #{idx + 1}
              </span>
              <LinkButton
                label={t("GC_REMOVE_TENANT")}
                className="gc-tenant-remove-btn"
                onClick={() => handleRemoveTenant(idx)}
              />
            </div>

            <div className={`gc-tenant-grid ${isEmployee ? "employee" : ""}`}>
              <div>
                <CardLabel>
                  {t("GC_FLOOR_UNIT")} <span className="astericColor">*</span>
                </CardLabel>
                <Dropdown
                  option={selectableFloorOptions}
                  optionKey="name"
                  selected={selectedFloor}
                  select={(val) => handleTenantFieldChange(idx, "floorNo", val.code)}
                  placeholder={t("GC_SELECT_FLOOR")}
                  t={t}
                />
              </div>

              <div>
                <CardLabel>
                  {t("GC_TENANT_MOBILE_NO")} <span className="astericColor">*</span>
                </CardLabel>
                <TextInput
                  type="text"
                  inputMode="numeric"
                  maxLength={10}
                  value={tenant.mobileNumber}
                  placeholder={t("GC_ENTER_MOBILE_NO")}
                  disable={lockIdentityFields}
                  onChange={(e) => {
                    if (lockIdentityFields) return;
                    const value = e.target.value.replace(/\D/g, "");
                    if (value.length > 10) return;
                    if (value.length > 0 && !/^[5-9]/.test(value)) return;
                    const previous = tenants[idx]?.mobileNumber || "";
                    if (value === previous) return;
                    const updated = [...tenants];
                    updated[idx] = {
                      ...updated[idx],
                      mobileNumber: value,
                      name: "",
                      email: "",
                      gender: "",
                      dateOfBirth: "",
                      guardianName: "",
                      relationShipType: "",
                      address: "",
                      profileLocked: false,
                      existingUser: null,
                      consent: null,
                      updateConsent: false,
                      createConsent: false,
                      declinedCreate: false,
                    };
                    tenantsRef.current = updated;
                    setTenants(updated);
                    if (value.length === 10) {
                      lookupTenantByMobile(tenant.id, value);
                    }
                  }}
                />
                <span className="gc-tenant-subtext">
                  {t("GC_TENANT_LOGIN_DISCLAIMER")}
                </span>
              </div>

              <div>
                <CardLabel>
                  {t("GC_TENANT_NAME")} <span className="astericColor">*</span>
                </CardLabel>
                <TextInput
                  value={tenant.name}
                  placeholder={t("GC_ENTER_TENANT_NAME")}
                  disable={lockIdentityFields}
                  onChange={(e) => handleProfileChange(tenant, "name", e.target.value)}
                />
              </div>

              <div>
                <CardLabel>{t("GC_TENANT_EMAIL_ID")}</CardLabel>
                <TextInput
                  type="text"
                  value={tenant.email}
                  placeholder={t("GC_ENTER_EMAIL_ID")}
                  disable={lockIdentityFields}
                  onChange={(e) => handleProfileChange(tenant, "email", e.target.value)}
                />
              </div>

              <div>
                <CardLabel>
                  {t("GC_DOB")} <span className="astericColor">*</span>
                </CardLabel>
                <TextInput
                  type="date"
                  name="dateOfBirth"
                  value={tenant.dateOfBirth || ""}
                  max={today()}
                  disable={lockIdentityFields}
                  onChange={(e) => updateTenantById(tenant.id, { dateOfBirth: e.target.value, updateConsent: false })}
                />
              </div>

              <div>
                <CardLabel>{t("GC_GENDER")}</CardLabel>
                <Dropdown
                  option={GENDER_OPTIONS}
                  optionKey="i18nKey"
                  selected={GENDER_OPTIONS.find((option) => option.code === codeOf(tenant.gender))}
                  select={(val) => updateTenantById(tenant.id, { gender: val?.code || "", updateConsent: false })}
                  disable={lockIdentityFields}
                  t={t}
                />
              </div>

              <div>
                <CardLabel>{t("GC_GUARDIAN_NAME")}</CardLabel>
                <TextInput
                  value={tenant.guardianName || ""}
                  onChange={(e) => handleProfileChange(tenant, "guardianName", e.target.value)}
                />
              </div>

              <div>
                <CardLabel>{t("GC_RELATIONSHIP")}</CardLabel>
                <Dropdown
                  option={RELATION_OPTIONS}
                  optionKey="i18nKey"
                  selected={RELATION_OPTIONS.find((option) => option.code === codeOf(tenant.relationShipType))}
                  select={(val) => updateTenantById(tenant.id, { relationShipType: val?.code || "", updateConsent: false })}
                  t={t}
                />
              </div>

              <div className="gc-tenant-span">
                <CardLabel>{t("GC_ADDRESS")}</CardLabel>
                <TextInput
                  value={tenant.address || ""}
                  onChange={(e) => handleProfileChange(tenant, "address", e.target.value)}
                />
              </div>

              {!isEmployee && tenant.existingUser && (
                <div className="gc-tenant-user-choice">
                  <CheckBox
                    label={t("GC_TENANT_UPDATE_USER_CONSENT")}
                    checked={Boolean(tenant.updateConsent)}
                    onChange={() => onUpdateConsentChange(tenant)}
                    styles={{ height: "auto" }}
                  />
                </div>
              )}

              {!isEmployee && !tenant.existingUser && tenant.consent === "create" && tenant.mobileNumber?.length === 10 && (
                <div className="gc-tenant-user-choice">
                  <CheckBox
                    label={t("GC_TENANT_CREATE_USER_CONSENT")}
                    checked={Boolean(tenant.createConsent)}
                    onChange={() => onCreateConsentChange(tenant)}
                    styles={{ height: "auto" }}
                  />
                </div>
              )}
            </div>
          </div>
        );
      })}
    </div>
  );
};

export const AddTenant = GCTenantDetails;
export default GCTenantDetails;
