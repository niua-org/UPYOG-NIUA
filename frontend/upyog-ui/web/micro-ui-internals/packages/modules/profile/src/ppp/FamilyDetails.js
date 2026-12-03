/**
 * @file FamilyDetails.js
 * @module ppp/FamilyDetails
 *
 * @description
 * Step component for the "Family Details" step of the Create Family / Join Family flow (PPP).
 * Rendered by the multi-step wizard when `config.key === "allFamilyDetails"`.
 *
 * Collects six logical sections:
 *  1. Father Details  — Alive?, First/Last Name, Aadhaar (alive) or Death Date + Certificate (deceased)
 *  2. Mother Details  — same shape as Father
 *  3. Marital Status  — drives visibility of Spouse section
 *  4. Spouse Details  — same shape as Father (no death certificate)
 *  5. Address Details — Type, House No, Street, Line1, Line2, Landmark, City, Locality, Pincode,
 *                       "Do you own the property?" (Yes/No). No address-proof upload.
 *  6. Electricity Details — Consumer No, Provider, Property Ownership (Owner/Rented),
 *                           [Rented only] Electricity Consume from where (ference-tracker>12 reference-tracker>8 referark marker-index=17 reference-tracker>x=13 reference-tracker>ence-trark marker-index=15 reference-tracker>r-index=14 reference-tracker>acker>Self/Ow<mark marker-index=9 reference-tracker>ner)
 *
 * "Same dex=10 reference-tracker>as HOF" checkbox:
 *  - Shown in Address and Electricity section headers ONLY w>-index=2 reference-tracker>arker-index=0 ker-index=4 reference-tracker>reference-tracker>hen the current user is NOT the HOF.
 *  - HOF is detected via getFamilyMembers().find(m => m.isHead === true).
 *  - On tick: prefills all address / electricity fields from
 *             sessionStorage["Family_Details"][hofUuid].allFamilyDetails and locks the section.
 *             `ownProperty` is prefilled but remains editable.
 *  - On untick: clears the section fields and restores editable mode.
 *  - Checkbox states are persisted in the payload as `_sameAddressAsHof` / `_sameElectricityAsHof`
 *    so back-navigation can restore the locked state.
 *
 * All collected data is stored under `formData.allFamilyDetails`
 * (config key confirmed in createfamilyconfig.js).
 *
 * @param {Object}   props.config    - Step config from the wizard (key, texts, isViewMode, …)
 * @param {Function} props.onSelect  - Wizard callback: onSelect(config.key, payload)
 * @param {Object}   props.formData  - Accumulated wizard form data
 */

import React, { useState, useEffect, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  Dropdown,
  FormStep,
  TextInput,
  DatePicker,
  Toast
} from "@nudmcdgnpm/digit-ui-react-components";
import { FormField, getFamilyMembers, formatMasterOptions } from "../utils";
import { AADHAAR_LENGTH } from "../utils/constants";
import DocumentUploadCard from "../utils/DocumentUploadCard";

const YES_NO_OPTIONS = [
  { code: "YES", i18nKey: "YES" },
  { code: "NO", i18nKey: "NO" },
];

const RELATIVES = ["father", "mother", "spouse"];
const RELATIVE_FIELDS = ["Alive", "FirstName", "LastName", "Aadhaar", "DeathDate", "DeathCertificate"];

const RESET_ON_CHANGE = {
  fatherAlive: ["fatherAadhaar", "fatherDeathDate", "fatherDeathCertificate"],
  motherAlive: ["motherAadhaar", "motherDeathDate", "motherDeathCertificate"],
  spouseAlive: ["spouseAadhaar", "spouseDeathDate"],
  maritalStatus: ["spouseAlive", "spouseFirstName", "spouseLastName", "spouseAadhaar", "spouseDeathDate"],
  addressCity: ["addressLocality"],
  propertyOwnership: ["electricityConsumeFrom"],
};




const ADDRESS_FIELDS_LIST = [
  "addressType", "addressHouseNo", "addressStreetName", "addressLine1",
  "addressLine2", "addressLandmark", "addressCity", "addressLocality",
  "addressPincode", "ownProperty",
];

const ELECTRICITY_FIELDS_LIST = [
  "electricityConsumerNo", "electricityProvider", "propertyOwnership", "electricityConsumeFrom",
];

const NAME_MAX_LENGTH = 50;
const NAME_REGEX = /^[A-Za-z\u0900-\u097F][A-Za-z\u0900-\u097F .'-]*$/;
const AADHAAR_REGEX = new RegExp(`^[2-9][0-9]{${AADHAAR_LENGTH - 1}}$`);
const PINCODE_REGEX = /^[0-9]{6}$/;
const CONSUMER_NO_REGEX = /^[A-Za-z0-9\-/]{1,20}$/;

// ─── Helpers ──────────────────────────────────────────────────────────────────

const isYes = (opt) => opt?.code === "YES";
const isNo = (opt) => opt?.code === "NO";
const isMarried = (opt) => opt?.code === "MARRIED";
const isRented = (opt) => opt?.code === "RENTED";

const blankFor = (key) =>
  /Alive$|DeathCertificate$|^maritalStatus$|City$|Locality$|Type$|Ownership$|ConsumeFrom$|ownProperty$/.test(key)
    ? null
    : "";

const todayISO = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
};

const formatAadhaar = (value = "") => String(value).replace(/(\d{4})(?=\d)/g, "$1 ").trim();

const splitName = (full = "") => {
  const parts = String(full || "").trim().split(/\s+/).filter(Boolean);
  return { first: parts[0] || "", last: parts.slice(1).join(" ") };
};

const isRelativeVisible = (prefix, form) => prefix !== "spouse" || isMarried(form.maritalStatus);

/**
 * Reads HOF's allFamilyDetails from sessionStorage["Family_Details"].
 * @param {string} hofUuid
 * @returns {Object|null}
 */
const getHofFamilyDetails = (hofUuid) => {
  if (!hofUuid) return null;
  try {
    const all = JSON.parse(sessionStorage.getItem("Digit.Family_Details") || "{}");
    return all?.value?.[hofUuid]?.allFamilyDetails || null;
  } catch {
    return null;
  }
};

const buildInitialForm = (saved = {}, profile = {}) => {
  const prefillNames = {
    father: splitName(profile.fatherName),
    mother: splitName(profile.motherName),
    spouse: splitName(profile.spouseName),
  };
  const form = {
    maritalStatus: null,
    addressType: null,
    addressHouseNo: "",
    addressStreetName: "",
    addressLine1: "",
    addressLine2: "",
    addressLandmark: "",
    addressCity: null,
    addressLocality: null,
    addressPincode: "",
    ownProperty: null,
    electricityConsumerNo: "",
    electricityProvider: "",
    propertyOwnership: null,
    electricityConsumeFrom: null,
  };
  RELATIVES.forEach((p) => {
    form[`${p}Alive`] = null;
    form[`${p}FirstName`] = prefillNames[p].first;
    form[`${p}LastName`] = prefillNames[p].last;
    form[`${p}Aadhaar`] = "";
    form[`${p}DeathDate`] = "";
    form[`${p}DeathCertificate`] = null;
  });
  return { ...form, ...saved };
};

// ─── SectionHeader ────────────────────────────────────────────────────────────

const SectionHeader = ({ title, showCheckbox, checkboxLabel, checked, onChange }) => (
  <div
    className="profile-section-header create-profile-section-title"
    style={{ gridColumn: "1 / -1", display: "flex", alignItems: "center", gap: "12px" }}
  >
    <span>{title}</span>
    {showCheckbox && (
      <label style={{ display: "flex", alignItems: "center", gap: "6px", fontWeight: "normal", cursor: "pointer" }}>
        <input type="checkbox" checked={!!checked} onChange={(e) => onChange(e.target.checked)} />
        {checkboxLabel}
      </label>
    )}
  </div>
);

// ─── RelativeFields ───────────────────────────────────────────────────────────

const RelativeFields = ({ prefix, form, errors, setField, t, disabled, maxDate, stateId, deathCertOptions }) => {
  const P = prefix.toUpperCase();
  const alive = form[`${prefix}Alive`];
  const hasDeathCertificate = prefix !== "spouse";
  

  return (
    <>
      <FormField label={t(`FAMILY_IS_${P}_ALIVE`)} required error={errors[`${prefix}Alive`]} t={t}>
        <Dropdown
          selected={alive}
          select={(v) => setField(`${prefix}Alive`, v)}
          option={YES_NO_OPTIONS}
          optionKey="i18nKey"
          t={t}
          placeholder={t("YES_NO")}
          disable={disabled}
        />
      </FormField>

      {alive && (
        <>
          <FormField label={t(`FAMILY_${P}_FIRST_NAME`)} required error={errors[`${prefix}FirstName`]} t={t}>
            <TextInput
              t={t}
              type="text"
              name={`${prefix}FirstName`}
              value={form[`${prefix}FirstName`]}
              placeholder={t(`FAMILY_${P}_FIRST_NAME`)}
              onChange={(e) => setField(`${prefix}FirstName`, e.target.value.slice(0, NAME_MAX_LENGTH))}
              disable={disabled}
            />
          </FormField>

          <FormField label={t(`FAMILY_${P}_LAST_NAME`)} error={errors[`${prefix}LastName`]} t={t}>
            <TextInput
              t={t}
              type="text"
              name={`${prefix}LastName`}
              value={form[`${prefix}LastName`]}
              placeholder={t(`FAMILY_${P}_LAST_NAME`)}
              onChange={(e) => setField(`${prefix}LastName`, e.target.value.slice(0, NAME_MAX_LENGTH))}
              disable={disabled}
            />
          </FormField>
        </>
      )}

      {isYes(alive) && (
        <FormField label={t(`FAMILY_${P}_AADHAAR_NUMBER`)} required error={errors[`${prefix}Aadhaar`]} t={t}>
          <TextInput
            t={t}
            type="text"
            name={`${prefix}Aadhaar`}
            value={formatAadhaar(form[`${prefix}Aadhaar`])}
            placeholder="XXXX XXXX XXXX"
            inputMode="numeric"
            maxLength={AADHAAR_LENGTH + Math.floor((AADHAAR_LENGTH - 1) / 4)}
            onChange={(e) => setField(`${prefix}Aadhaar`, e.target.value.replace(/\D/g, "").slice(0, AADHAAR_LENGTH))}
            disable={disabled}
          />
        </FormField>
      )}

      {isNo(alive) && (
        <>
          <FormField label={t(`FAMILY_${P}_DEATH_DATE`)} required error={errors[`${prefix}DeathDate`]} t={t}>
            <DatePicker
              date={form[`${prefix}DeathDate`]}
              max={maxDate}
              onChange={(v) => setField(`${prefix}DeathDate`, v)}
              placeholder="DD/MM/YYYY"
              disabled={disabled}
            />
          </FormField>

          {hasDeathCertificate && (
            <DocumentUploadCard
              label={t(`FAMILY_${P}_DEATH_CERTIFICATE`)}
              options={deathCertOptions}
              selectedType={deathCertOptions[0]}
              onSelectType={() => {}}
              typePlaceholder={t("CHOOSE_DOCUMENT_TYPE")}
              file={form[`${prefix}DeathCertificate`]}
              onFileChange={(f) => setField(`${prefix}DeathCertificate`, f)}
              error={errors[`${prefix}DeathCertificate`]}
              t={t}
              stateId={stateId}
              disabled={disabled}
            />
          )}
        </>
      )}
    </>
  );
};

// ─── AddressSection ───────────────────────────────────────────────────────────
const AddressSection = ({ form, errors, setField, t, disabled, allCities, structuredLocalities, addressTypeOptions }) => (
  <>
    <FormField label={t("COMMON_ADDRESS_TYPE")} required error={errors.addressType} t={t}>
      <Dropdown
        selected={form.addressType}
        select={(v) => setField("addressType", v)}
        option={addressTypeOptions}
        optionKey="i18nKey"
        t={t}
        placeholder={t("SELECT")}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("HOUSE_NO")} required error={errors.addressHouseNo} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressHouseNo"
        value={form.addressHouseNo}
        placeholder={t("HOUSE_NO")}
        onChange={(e) => setField("addressHouseNo", e.target.value)}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("STREET_NAME")} required error={errors.addressStreetName} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressStreetName"
        value={form.addressStreetName}
        placeholder={t("STREET_NAME")}
        onChange={(e) => setField("addressStreetName", e.target.value)}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("ADDRESS_LINE1")} required error={errors.addressLine1} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressLine1"
        value={form.addressLine1}
        placeholder={t("ADDRESS_LINE1")}
        onChange={(e) => setField("addressLine1", e.target.value)}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("ADDRESS_LINE2")} required error={errors.addressLine2} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressLine2"
        value={form.addressLine2}
        placeholder={t("ADDRESS_LINE2")}
        onChange={(e) => setField("addressLine2", e.target.value)}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("LANDMARK")} error={errors.addressLandmark} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressLandmark"
        value={form.addressLandmark}
        placeholder={t("LANDMARK")}
        onChange={(e) => setField("addressLandmark", e.target.value)}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("CITY")} required error={errors.addressCity} t={t}>
      <Dropdown
        selected={form.addressCity}
        select={(v) => setField("addressCity", v)}
        option={allCities || []}
        optionKey="i18nKey"
        t={t}
        placeholder={t("SELECT")}
        disable={disabled}
        optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
      />
    </FormField>

    <FormField label={t("LOCALITY")} required error={errors.addressLocality} t={t}>
      <Dropdown
        selected={form.addressLocality}
        select={(v) => setField("addressLocality", v)}
        option={structuredLocalities}
        optionKey="i18nKey"
        t={t}
        placeholder={t("SELECT")}
        disable={disabled || !form.addressCity}
        optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
      />
    </FormField>

    <FormField label={t("PINCODE")} required error={errors.addressPincode} t={t}>
      <TextInput
        t={t}
        type="text"
        name="addressPincode"
        value={form.addressPincode}
        placeholder={t("PINCODE")}
        inputMode="numeric"
        maxLength={6}
        onChange={(e) => setField("addressPincode", e.target.value.replace(/\D/g, "").slice(0, 6))}
        disable={disabled}
      />
    </FormField>

    {/* Last field in Address section — no upload, just ownership question */}
    <FormField label={t("FAMILY_OWN_PROPERTY_QUESTION")} required error={errors.ownProperty} t={t}>
      <Dropdown
        selected={form.ownProperty}
        select={(v) => setField("ownProperty", v)}
        option={YES_NO_OPTIONS}
        optionKey="i18nKey"
        t={t}
        placeholder={t("YES_NO")}
        disable={disabled}
      />
    </FormField>
  </>
);

// ─── ElectricitySection ───────────────────────────────────────────────────────

const ElectricitySection = ({ form, errors, setField, t, disabled, ownerShipOptions, consumptionForm }) => (
  <>
    <FormField label={t("FAMILY_ELECTRICITY_CONSUMER_NO")} required error={errors.electricityConsumerNo} t={t}>
      <TextInput
        t={t}
        type="text"
        name="electricityConsumerNo"
        value={form.electricityConsumerNo}
        placeholder={t("FAMILY_ELECTRICITY_CONSUMER_NO")}
        onChange={(e) => setField("electricityConsumerNo", e.target.value.slice(0, 20))}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("FAMILY_ELECTRICITY_PROVIDER")} required error={errors.electricityProvider} t={t}>
      <TextInput
        t={t}
        type="text"
        name="electricityProvider"
        value={form.electricityProvider}
        placeholder={t("FAMILY_ELECTRICITY_PROVIDER")}
        onChange={(e) => setField("electricityProvider", e.target.value.slice(0, 100))}
        disable={disabled}
      />
    </FormField>

    <FormField label={t("FAMILY_PROPERTY_OWNERSHIP")} required error={errors.propertyOwnership} t={t}>
      <Dropdown
        selected={form.propertyOwnership}
        select={(v) => setField("propertyOwnership", v)}
        option={ownerShipOptions}
        optionKey="i18nKey"
        t={t}
        placeholder={t("SELECT")}
        disable={disabled}
      />
    </FormField>

    {isRented(form.propertyOwnership) && (
      <FormField label={t("FAMILY_ELECTRICITY_CONSUME_FROM")} required error={errors.electricityConsumeFrom} t={t}>
        <Dropdown
          selected={form.electricityConsumeFrom}
          select={(v) => setField("electricityConsumeFrom", v)}
          option={consumptionForm}
          optionKey="i18nKey"
          t={t}
          placeholder={t("SELECT")}
          disable={disabled}
        />
      </FormField>
    )}
  </>
);

// ─── Main Component ───────────────────────────────────────────────────────────

const FamilyDetails = ({ config, onSelect, formData }) => {
  const { t } = useTranslation();
  const stateId = Digit.ULBService.getStateId() || Digit.ULBService.getCurrentTenantId();

  /**
   * Fetch all "Family" MDMS dropdown masters in a single request.
   * Note: `useEnabledMDMS` resolves asynchronously, so destructured lists default to `[]`
   * to keep dropdowns and effects safe before the API responds.
   */
  const { data: familyDetails = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [
      { name: "MartialStatus" },
      { name: "PropertyOwnership" },
      { name: "ElectricityConsumptionFrom" }
    ],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          MARITAL_STATUS_OPTIONS: formatMasterOptions(family.MartialStatus),
          PROPERTY_OWNERSHIP_OPTIONS: formatMasterOptions(family.PropertyOwnership),
          ELECTRICITY_CONSUME_FROM_OPTIONS: formatMasterOptions(family.ElectricityConsumptionFrom)
        };
      },
    }
  );

  const {
    MARITAL_STATUS_OPTIONS = [],
    PROPERTY_OWNERSHIP_OPTIONS = [],
    ELECTRICITY_CONSUME_FROM_OPTIONS = []
  } = familyDetails;

   const { data: ADDRESS_TYPE_OPTIONS = [] } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "common-masters",
    [{ name: "AddressType" }],
    {
      select: (data) =>
        (data?.["common-masters"]?.AddressType || []).map((d) => ({
          code: d.code,
          name: d.name,
          i18nKey: `${d.code}`,
        })),
    }
  );
  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;

  const saved = formData?.[config?.key] || {};
  const profileStep = formData?.profileDetails || {};

  const [form, setFormState] = useState(() => buildInitialForm(saved, profileStep));
  const [errors, setErrors] = useState({});
  const [toast, setToast] = useState(null);

  const [sameAddressAsHof, setSameAddressAsHof] = useState(() => !!saved._sameAddressAsHof);
  const [sameElectricityAsHof, setSameElectricityAsHof] = useState(() => !!saved._sameElectricityAsHof);

  const maxDate = todayISO();

  const deathCertOptions = useMemo(
    () => [{ code: "DEATH_CERTIFICATE", i18nKey: "FAMILY_DEATH_CERTIFICATE", name: t("FAMILY_DEATH_CERTIFICATE") }],
    [t]
  );

  // ── HOF detection ──────────────────────────────────────────────────────────
  const currentMemberUuid = searchParams.get("member");
  const hofMember = useMemo(() => getFamilyMembers().find((m) => m.isHead === true), []);
  const showSameAsHof = !!(hofMember && hofMember.userUuid !== currentMemberUuid);
  const hofData = useMemo(
    () => (showSameAsHof ? getHofFamilyDetails(hofMember.userUuid) : null),
    [showSameAsHof, hofMember]
  );


  // ── City / Locality hooks ──────────────────────────────────────────────────
  const { data: allCities } = Digit.Hooks.useTenants();

  const { data: fetchedLocalities } = Digit.Hooks.useBoundaryLocalities(
    form.addressCity?.code,
    "revenue",
    { enabled: !!form.addressCity },
    t
  );

  const structuredLocalities = useMemo(
    () =>
      (fetchedLocalities || []).map((l) => ({
        i18nKey: l.i18nkey,
        code: l.code,
        label: l.label,
        area: l.area,
        boundaryNum: l.boundaryNum,
      })),
    [fetchedLocalities]
  );

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 4000);
    return () => clearTimeout(timer);
  }, [toast]);

  // ── Field setter ───────────────────────────────────────────────────────────
  const setField = (field, value) => {
    const changed = (form[field]?.code ?? form[field]) !== (value?.code ?? value);
    const dependents = changed ? RESET_ON_CHANGE[field] || [] : [];
    setFormState((prev) => {
      const next = { ...prev, [field]: value };
      dependents.forEach((k) => { next[k] = blankFor(k); });
      return next;
    });
    setErrors((prev) => {
      const next = { ...prev, [field]: null };
      dependents.forEach((k) => { next[k] = null; });
      return next;
    });
  };

  // ── "Same as HOF" toggle handlers ─────────────────────────────────────────
  const handleSameAddressToggle = (checked) => {
    setSameAddressAsHof(checked);
    if (checked && hofData) {
      setFormState((prev) => {
        const next = { ...prev };
        ADDRESS_FIELDS_LIST.forEach((k) => { next[k] = hofData[k] ?? blankFor(k); });
        return next;
      });
      setErrors((prev) => {
        const next = { ...prev };
        ADDRESS_FIELDS_LIST.forEach((k) => { next[k] = null; });
        return next;
      });
    } else {
      setFormState((prev) => {
        const next = { ...prev };
        ADDRESS_FIELDS_LIST.forEach((k) => { next[k] = blankFor(k); });
        return next;
      });
    }
  };

  const handleSameElectricityToggle = (checked) => {
    setSameElectricityAsHof(checked);
    if (checked && hofData) {
      setFormState((prev) => {
        const next = { ...prev };
        ELECTRICITY_FIELDS_LIST.forEach((k) => { next[k] = hofData[k] ?? blankFor(k); });
        return next;
      });
      setErrors((prev) => {
        const next = { ...prev };
        ELECTRICITY_FIELDS_LIST.forEach((k) => { next[k] = null; });
        return next;
      });
    } else {
      setFormState((prev) => {
        const next = { ...prev };
        ELECTRICITY_FIELDS_LIST.forEach((k) => { next[k] = blankFor(k); });
        return next;
      });
    }
  };

  // ── Validation ─────────────────────────────────────────────────────────────
  const collectErrors = () => {
    const e = {};
    const aadhaarOwners = {};

    if (!form.maritalStatus) e.maritalStatus = "FAMILY_MARITAL_STATUS_REQUIRED";

    RELATIVES.forEach((p) => {
      if (!isRelativeVisible(p, form)) return;
      const alive = form[`${p}Alive`];
      if (!alive) { e[`${p}Alive`] = "FAMILY_ALIVE_REQUIRED"; return; }

      const first = form[`${p}FirstName`]?.trim();
      const last = form[`${p}LastName`]?.trim();
      if (!first) e[`${p}FirstName`] = "FAMILY_FIRST_NAME_REQUIRED";
      else if (!NAME_REGEX.test(first)) e[`${p}FirstName`] = "FAMILY_NAME_INVALID";
      if (last && !NAME_REGEX.test(last)) e[`${p}LastName`] = "FAMILY_NAME_INVALID";

      if (isYes(alive)) {
        const aadhaar = form[`${p}Aadhaar`];
        if (!aadhaar) e[`${p}Aadhaar`] = "FAMILY_AADHAAR_REQUIRED";
        else if (!AADHAAR_REGEX.test(aadhaar)) e[`${p}Aadhaar`] = "FAMILY_AADHAAR_INVALID";
        else (aadhaarOwners[aadhaar] = aadhaarOwners[aadhaar] || []).push(`${p}Aadhaar`);
      } else {
        const death = form[`${p}DeathDate`];
        if (!death) e[`${p}DeathDate`] = "FAMILY_DEATH_DATE_REQUIRED";
        else if (death > maxDate) e[`${p}DeathDate`] = "FAMILY_DEATH_DATE_FUTURE";
      }
    });

    Object.values(aadhaarOwners).forEach((keys) => {
      if (keys.length > 1) keys.forEach((k) => (e[k] = "FAMILY_AADHAAR_DUPLICATE"));
    });

    // Address validations
    if (!form.addressType) e.addressType = "FAMILY_ADDRESS_TYPE_REQUIRED";
    if (!form.addressHouseNo?.trim()) e.addressHouseNo = "FAMILY_HOUSE_NO_REQUIRED";
    if (!form.addressStreetName?.trim()) e.addressStreetName = "FAMILY_STREET_NAME_REQUIRED";
    if (!form.addressLine1?.trim()) e.addressLine1 = "FAMILY_ADDRESS_LINE1_REQUIRED";
    if (!form.addressLine2?.trim()) e.addressLine2 = "FAMILY_ADDRESS_LINE2_REQUIRED";
    if (!form.addressCity) e.addressCity = "FAMILY_CITY_REQUIRED";
    if (!form.addressLocality) e.addressLocality = "FAMILY_LOCALITY_REQUIRED";
    if (!form.addressPincode) e.addressPincode = "FAMILY_PINCODE_REQUIRED";
    else if (!PINCODE_REGEX.test(form.addressPincode)) e.addressPincode = "FAMILY_PINCODE_INVALID";
    if (!form.ownProperty) e.ownProperty = "FAMILY_OWN_PROPERTY_REQUIRED";

    // Electricity validations
    if (!form.electricityConsumerNo?.trim()) e.electricityConsumerNo = "FAMILY_CONSUMER_NO_REQUIRED";
    else if (!CONSUMER_NO_REGEX.test(form.electricityConsumerNo.trim())) e.electricityConsumerNo = "FAMILY_CONSUMER_NO_INVALID";
    if (!form.electricityProvider?.trim()) e.electricityProvider = "FAMILY_PROVIDER_REQUIRED";
    if (!form.propertyOwnership) e.propertyOwnership = "FAMILY_PROPERTY_OWNERSHIP_REQUIRED";
    if (isRented(form.propertyOwnership) && !form.electricityConsumeFrom) {
      e.electricityConsumeFrom = "FAMILY_CONSUME_FROM_REQUIRED";
    }

    return e;
  };

  const isFormComplete = Object.keys(collectErrors()).length === 0;

  const validateForm = () => {
    const next = collectErrors();
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const compilePayload = () => {
    const payload = { ...form };

    RELATIVES.forEach((p) => {
      if (!isRelativeVisible(p, form)) {
        RELATIVE_FIELDS.forEach((k) => { payload[`${p}${k}`] = blankFor(`${p}${k}`); });
        return;
      }
      const alive = form[`${p}Alive`];
      if (!isYes(alive)) payload[`${p}Aadhaar`] = "";
      if (!isNo(alive)) { payload[`${p}DeathDate`] = ""; payload[`${p}DeathCertificate`] = null; }
    });

    ["fatherFirstName", "fatherLastName", "motherFirstName", "motherLastName", "spouseFirstName", "spouseLastName"]
      .forEach((k) => { payload[k] = (payload[k] || "").trim(); });

    if (!isRented(form.propertyOwnership)) payload.electricityConsumeFrom = null;

    // Persist checkbox states for back-navigation restore
    payload._sameAddressAsHof = sameAddressAsHof;
    payload._sameElectricityAsHof = sameElectricityAsHof;

    return payload;
  };

  const handleNext = () => {
    if (isViewMode) { onSelect(config.key, compilePayload()); return; }
    if (!validateForm()) {
      setToast({ error: true, label: t("PLEASE_FILL_MANDATORY_FIELDS") });
      return;
    }
    onSelect(config.key, compilePayload());
  };

  const relativeProps = { form, errors, setField, t, disabled: isViewMode, maxDate, stateId, deathCertOptions };

  return (
    <React.Fragment>
      <FormStep
        config={{
          ...config,
          texts: {
            ...config?.texts,
            header: config?.texts?.header || "FAMILY_DETAILS_HEADER",
            submitBarLabel: isViewMode ? "COMMON_NEXT" : (config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT"),
          },
        }}
        onSelect={handleNext}
        isDisabled={isViewMode ? false : !isFormComplete}
        t={t}
      >
        <div className="profile-grid-3col">
          {/* ── Family Details ── */}
          <RelativeFields prefix="father" {...relativeProps} />
          <RelativeFields prefix="mother" {...relativeProps} />

          <FormField label={t("FAMILY_MARITAL_STATUS")} required error={errors.maritalStatus} t={t}>
            <Dropdown
              selected={form.maritalStatus}
              select={(v) => setField("maritalStatus", v)}
              option={MARITAL_STATUS_OPTIONS}
              optionKey="i18nKey"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {isRelativeVisible("spouse", form) && <RelativeFields prefix="spouse" {...relativeProps} />}

          {/* ── Address Details ── */}
          <SectionHeader
            title={t("FAMILY_ADDRESS_DETAILS_HEADER")}
            showCheckbox={showSameAsHof}
            checkboxLabel={t("FAMILY_SAME_AS_HOF")}
            checked={sameAddressAsHof}
            onChange={handleSameAddressToggle}
          />
          <AddressSection
            form={form}
            errors={errors}
            setField={setField}
            t={t}
            disabled={isViewMode || sameAddressAsHof}
            allCities={allCities}
            structuredLocalities={structuredLocalities}
            addressTypeOptions={ADDRESS_TYPE_OPTIONS}
          />

          {/* ── Electricity Details ── */}
          <SectionHeader
            title={t("FAMILY_ELECTRICITY_DETAILS_HEADER")}
            showCheckbox={showSameAsHof}
            checkboxLabel={t("FAMILY_SAME_AS_HOF")}
            checked={sameElectricityAsHof}
            onChange={handleSameElectricityToggle}
          />
          <ElectricitySection
            form={form}
            errors={errors}
            setField={setField}
            t={t}
            disabled={isViewMode || sameElectricityAsHof}
            ownerShipOptions={PROPERTY_OWNERSHIP_OPTIONS}
            consumptionForm={ELECTRICITY_CONSUME_FROM_OPTIONS}
          />

        </div>
      </FormStep>

      {toast && (
        <div className="profile-toast-container">
          <Toast error={toast.error} label={toast.label} onClose={() => setToast(null)} />
        </div>
      )}
    </React.Fragment>
  );
};

export default FamilyDetails;