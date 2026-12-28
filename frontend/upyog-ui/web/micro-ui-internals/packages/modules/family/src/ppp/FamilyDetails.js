/**
 *
 * Step component for the "Family Details" step of the Create Family / Join Family flow (PPP).
 * Rendered by the multi-step wizard when `config.key === "allFamilyDetails"`.
 *
 * Collects six logical sections:
 *  1. Father Details  — Alive?, First/Last Name, Aadhaar (alive) or Death Date + Certificate (deceased)
 *  2. Mother Details  — same shape as Father
 *  3. Marital Status  — drives visibility of Spouse section
 *  4. Spouse Details  — same shape as Father (Death Date + Certificate when deceased)
 *  5. Address Details — Type, House No, Street, Line1, Line2, Landmark, City, Locality, Pincode,
 *                       "Do you own the property?" (Yes/No), required address-proof upload,
 *                       and an informational disclaimer.
 *  6. Electricity Details — Consumer No, Provider, Property Ownership (Owner/Rented),
 *                           [Rented only] Electricity Consume from (Self/Owner), optional bill proof
 *
 * Address & Electricity visibility:
 *  - Rendered (and validated) only when the current member is the HOF (or no HOF is identified yet).
 *  - When the HOF fills another member's details, both sections are hidden and sent blank in the payload.
 *  - HOF is detected via getFamilyMembers().find(m => m.isHead === true).
 * - The Save & Next action shows the count of missing mandatory fields; missing required uploads
 *   show a count-free reminder directly below their upload control.
 *
 * The ownership disclaimer is keyboard/touch accessible and styled responsively.
 * All collected data is stored under `formData.allFamilyDetails`.
 *
 * @param {Object}   props.config    - Step config from the wizard (key, texts, isViewMode, …)
 * @param {Function} props.onSelect  - Wizard callback: onSelect(config.key, payload)
 * @param {Object}   props.formData  - Accumulated wizard form data.
 * @returns {React.ReactElement} Family Details form step.
 */

import React, { useState, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { Dropdown, FormStep, TextInput, DatePicker, Toast, InfoBannerIcon, CardLabelError } from "@nudmcdgnpm/digit-ui-react-components";
import { FormField, getFamilyMembers, formatMasterOptions } from "../utils";
import MandatoryFieldsNote from "../utils/MandatoryFieldsNote";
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
  spouseAlive: ["spouseAadhaar", "spouseDeathDate", "spouseDeathCertificate"],
  maritalStatus: ["spouseAlive", "spouseFirstName", "spouseLastName", "spouseAadhaar", "spouseDeathDate", "spouseDeathCertificate", "divorceCertificate"],
  addressCity: ["addressLocality"],
  propertyOwnership: ["electricityConsumeFrom"],
};

const ADDRESS_FIELDS_LIST = [
  "addressHouseNo",
  "addressStreetName",
  "addressLine1",
  "addressLine2",
  "addressLandmark",
  "addressCity",
  "addressLocality",
  "addressPincode",
  "ownProperty",
  "addressProof"
];

const ELECTRICITY_FIELDS_LIST = ["electricityConsumerNo", "electricityProvider", "propertyOwnership", "electricityConsumeFrom", "electricityBillProof"];

const NAME_MAX_LENGTH = 50;
const NAME_REGEX = /^[A-Za-z\u0900-\u097F][A-Za-z\u0900-\u097F .'-]*$/;
const PINCODE_REGEX = /^[0-9]{6}$/;
const CONSUMER_NO_REGEX = /^[A-Za-z0-9\-/]{1,20}$/;

// ─── Helpers ──────────────────────────────────────────────────────────────────

const isYes = (opt) => opt?.code === "YES";
const isNo = (opt) => opt?.code === "NO";
const isMarried = (opt) => opt?.code === "MARRIED";
const isDivorced = (opt) => opt?.code === "DIVORCED";
const isRented = (opt) => opt?.code === "RENTED";

const blankFor = (key) =>
  /Alive$|Certificate$|Proof$|^maritalStatus$|City$|Locality$|Type$|Ownership$|ConsumeFrom$|ownProperty$/.test(key) ? null : "";

const InfoTooltip = ({ text }) => {
  const [isOpen, setIsOpen] = useState(false);

  return (
    <button
      type="button"
      className={`tooltip family-details-tooltip${isOpen ? " is-open" : ""}`}
      aria-label={text}
      aria-expanded={isOpen}
      onClick={() => setIsOpen((open) => !open)}
    >
      <span className="family-details-tooltip-icon">
        <InfoBannerIcon />
      </span>
      <span className="tooltiptext family-details-tooltip-text" role="tooltip">
        {text}
      </span>
    </button>
  );
};

const todayISO = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
};

const formatAadhaar = (value = "") =>
  String(value)
    .replace(/(\d{4})(?=\d)/g, "$1 ")
    .trim();

const splitName = (full = "") => {
  const parts = String(full || "")
    .trim()
    .split(/\s+/)
    .filter(Boolean);
  return { first: parts[0] || "", last: parts.slice(1).join(" ") };
};

const isRelativeVisible = (prefix, form) => prefix !== "spouse" || isMarried(form.maritalStatus);

const getDuplicateAadhaarFields = (form) => {
  const aadhaarFields = RELATIVES
    .filter((prefix) => isRelativeVisible(prefix, form) && isYes(form[`${prefix}Alive`]))
    .map((prefix) => [`${prefix}Aadhaar`, form[`${prefix}Aadhaar`]])
    .filter(([, value]) => value);
  const counts = new Map();
  aadhaarFields.forEach(([, value]) => counts.set(value, (counts.get(value) || 0) + 1));
  return new Set(aadhaarFields.filter(([, value]) => counts.get(value) > 1).map(([field]) => field));
};

const buildInitialForm = (saved = {}, profile = {}) => {
  const prefillNames = {
    father: splitName(profile.fatherName),
    mother: splitName(profile.motherName),
    spouse: splitName(profile.spouseName),
  };
  const form = {
    maritalStatus: null,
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
    divorceCertificate: null,
    addressProof: null,
    electricityBillProof: null,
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

const SectionHeader = ({ title, tooltip }) => (
  <div className="profile-section-header create-profile-section-title family-details-section-header">
    <span>{title}</span>
    {tooltip && (
      <span className="tooltip family-details-tooltip" tabIndex={0} aria-label={tooltip}>
        <span className="family-details-tooltip-icon">
          <InfoBannerIcon />
        </span>
        <span className="tooltiptext family-details-tooltip-text" role="tooltip">
          {tooltip}
        </span>
      </span>
    )}
  </div>
);

// ─── RelativeFields ───────────────────────────────────────────────────────────

const RelativeFields = ({ prefix, form, errors, apiValidationErrors, duplicateAadhaarFields, setField, t, disabled, maxDate, stateId }) => {
  const P = prefix.toUpperCase();
  const alive = form[`${prefix}Alive`];
  const aadhaarField = `${prefix}Aadhaar`;
  const aadhaarValidation = duplicateAadhaarFields.has(aadhaarField)
    ? { status: "invalid", message: "FAMILY_AADHAAR_DUPLICATE", value: form[aadhaarField] }
    : apiValidationErrors[aadhaarField];

  return (
    <>
      <FormField label={t(`FAMILY_IS_${P}_ALIVE`)} required error={errors[`${prefix}Alive`]} t={t}>
        <Dropdown
          selected={alive}
          select={(v) => setField(`${prefix}Alive`, v)}
          option={YES_NO_OPTIONS}
          optionKey="i18nKey"
          t={t}
          placeholder={t("SELECT")}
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
        <FormField
          label={t(`FAMILY_${P}_AADHAAR_NUMBER`)}
          required
          error={errors[aadhaarField] === "FAMILY_AADHAAR_DUPLICATE" ? null : errors[aadhaarField]}
          t={t}
        >
          <>
            <div className="profile-api-validation-input-wrap">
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
                className="profile-api-validation-field"
              />
              {aadhaarValidation?.value === form[aadhaarField] && (
                <span
                  className={`profile-api-validation-icon profile-api-validation-icon-${aadhaarValidation.status}`}
                  role="status"
                  aria-label={
                    aadhaarValidation.status === "valid"
                      ? t("PROFILE_VALIDATED")
                      : aadhaarValidation.status === "invalid"
                        ? t(aadhaarValidation.message)
                        : t("COMMON_VALIDATING")
                  }
                  title={
                    aadhaarValidation.status === "invalid"
                      ? t(aadhaarValidation.message)
                      : undefined
                  }
                >
                  {aadhaarValidation.status === "valid"
                    ? "✓"
                    : aadhaarValidation.status === "invalid"
                      ? "✕"
                      : "…"}
                </span>
              )}
            </div>
            {aadhaarValidation?.status === "invalid" && aadhaarValidation.value === form[aadhaarField] && (
                <CardLabelError className="profile-api-validation-error">
                  {t(aadhaarValidation.message)}
                </CardLabelError>
              )}
          </>
        </FormField>
      )}

      {isNo(alive) && (
        <>
          <FormField label={t(`FAMILY_${P}_DEATH_DATE`)} required error={errors[`${prefix}DeathDate`]} t={t}>
            <div className="family-details-date-picker">
              <DatePicker
                date={form[`${prefix}DeathDate`]}
                max={maxDate}
                onChange={(v) => setField(`${prefix}DeathDate`, v)}
                placeholder="DD/MM/YYYY"
                disabled={disabled}
              />
            </div>
          </FormField>

          <DocumentUploadCard
            label={t(`FAMILY_${P}_DEATH_CERTIFICATE`)}
            showTypeSelector={false}
            file={form[`${prefix}DeathCertificate`]}
            onFileChange={(f) => setField(`${prefix}DeathCertificate`, f)}
            error={errors[`${prefix}DeathCertificate`]}
            t={t}
            stateId={stateId}
            disabled={disabled}
            required
            showMandatoryFieldsNote
          />
        </>
      )}
    </>
  );
};

// ─── AddressSection ───────────────────────────────────────────────────────────
const AddressSection = ({ form, errors, setField, t, disabled, allCities, structuredLocalities, stateId }) => (
  <>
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
        className="family-details-city-dropdown"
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
        className="family-details-locality-dropdown"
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
    <FormField
      label={t("FAMILY_OWN_PROPERTY_QUESTION")}
      labelSuffix={
        <span className="tooltip family-details-tooltip" tabIndex={0} aria-label={t("OWN_ADDRESS_TOOLTIP")}>
          <span className="family-details-tooltip-icon">
            <InfoBannerIcon />
          </span>
          <span className="tooltiptext family-details-tooltip-text" role="tooltip">{t("OWN_ADDRESS_TOOLTIP")}</span>
        </span>
      }
      required
      error={errors.ownProperty}
      t={t}
    >
      <Dropdown
        selected={form.ownProperty}
        select={(v) => setField("ownProperty", v)}
        option={YES_NO_OPTIONS}
        optionKey="i18nKey"
        t={t}
        placeholder={t("SELECT")}
        disable={disabled}
      />
    </FormField>
    <DocumentUploadCard
      label={t("FAMILY_ADDRESS_PROOF")}
      required
      showTypeSelector={false}
      file={form.addressProof}
      onFileChange={(f) => setField("addressProof", f)}
      error={errors.addressProof}
      t={t}
      stateId={stateId}
      disabled={disabled}
      showMandatoryFieldsNote
    />
  </>
);

// ─── ElectricitySection ───────────────────────────────────────────────────────

const ElectricitySection = ({ form, errors, setField, t, disabled, ownerShipOptions, consumptionForm, stateId }) => (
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
    <DocumentUploadCard
      label={t("FAMILY_ELECTRICITY_BILL_PROOF")}
      showTypeSelector={false}
      file={form.electricityBillProof}
      onFileChange={(f) => setField("electricityBillProof", f)}
      error={errors.electricityBillProof}
      t={t}
      stateId={stateId}
      disabled={disabled}
    />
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
    [{ name: "MartialStatus" }, { name: "PropertyOwnership" }, { name: "ElectricityConsumptionFrom" }],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          MARITAL_STATUS_OPTIONS: formatMasterOptions(family.MartialStatus),
          PROPERTY_OWNERSHIP_OPTIONS: formatMasterOptions(family.PropertyOwnership),
          ELECTRICITY_CONSUME_FROM_OPTIONS: formatMasterOptions(family.ElectricityConsumptionFrom),
        };
      },
    },
  );

  const { MARITAL_STATUS_OPTIONS = [], PROPERTY_OWNERSHIP_OPTIONS = [], ELECTRICITY_CONSUME_FROM_OPTIONS = [] } = familyDetails;

  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const profileStep = formData?.profileDetails || {};
  const [form, setFormState] = useState(() => buildInitialForm(saved, profileStep));
  const [errors, setErrors] = useState({});
  const [apiValidationErrors, setApiValidationErrors] = useState({});
  const [toast, setToast] = useState(null);
  const [validatingAadhaar, setValidatingAadhaar] = useState(false);
  const maxDate = todayISO();

  // ── HOF detection ──────────────────────────────────────────────────────────
  const currentMemberUuid = searchParams.get("member");
  const hofMember = useMemo(() => getFamilyMembers().find((m) => m.isHead === true), []);
  // Hide only when a specific non-HOF member's form is open; no `member` param = own (HOF) details
  const hideAddressElectricity = !!(hofMember && currentMemberUuid && hofMember.userUuid !== currentMemberUuid);

  // ── City / Locality hooks ──────────────────────────────────────────────────
  const { data: allCities } = Digit.Hooks.useTenants();

  const { data: fetchedLocalities } = Digit.Hooks.useBoundaryLocalities(form.addressCity?.code, "revenue", { enabled: !!form.addressCity }, t);

  const structuredLocalities = useMemo(
    () =>
      (fetchedLocalities || []).map((l) => ({
        i18nKey: l.i18nkey,
        code: l.code,
        label: l.label,
        area: l.area,
        boundaryNum: l.boundaryNum,
      })),
    [fetchedLocalities],
  );

  const validateAadhaar = async (field, value) => {
    setApiValidationErrors((prev) => ({ ...prev, [field]: { value, status: "loading", message: null } }));
    let result;
    try {
      const response = await Digit.FamilyService.validateAadhaar({ aadhaarNumber: value });
      result =
        response?.isVerified === true
          ? { status: "valid", message: null }
          : { status: "invalid", message: response?.message || "FAMILY_AADHAAR_INVALID" };
    } catch (err) {
      result = {
        status: "invalid",
        message:
          err?.response?.data?.message ||
          err?.response?.data?.Errors?.[0]?.message ||
          err?.response?.data?.Errors?.[0]?.description ||
          "CORE_COMMON_ERROR",
      };
    }

    setApiValidationErrors((prev) =>
      prev[field]?.value === value ? { ...prev, [field]: { value, ...result } } : prev,
    );
    return { field, value, ...result };
  };

  // ── Field setter ───────────────────────────────────────────────────────────
  const setField = (field, value) => {
    const changed = (form[field]?.code ?? form[field]) !== (value?.code ?? value);
    const nextForm = { ...form, [field]: value };
    const dependents = changed ? RESET_ON_CHANGE[field] || [] : [];
    setFormState((prev) => {
      const next = { ...prev, [field]: value };
      dependents.forEach((k) => {
        next[k] = blankFor(k);
      });
      return next;
    });
    setErrors((prev) => {
      const next = { ...prev, [field]: null };
      dependents.forEach((k) => {
        next[k] = null;
      });
      return next;
    });
    setApiValidationErrors((prev) => {
      const next = { ...prev };
      delete next[field];
      dependents.forEach((k) => delete next[k]);
      return next;
    });
    if (
      /^(father|mother|spouse)Aadhaar$/.test(field) &&
      value.length === AADHAAR_LENGTH &&
      changed &&
      !getDuplicateAadhaarFields(nextForm).has(field)
    ) {
      validateAadhaar(field, value);
    }
  };

  // ── Validation ─────────────────────────────────────────────────────────────
  const collectErrors = () => {
    const e = {};
    if (!form.maritalStatus) e.maritalStatus = "FAMILY_MARITAL_STATUS_REQUIRED";
    if (isDivorced(form.maritalStatus) && !form.divorceCertificate) e.divorceCertificate = "FAMILY_DIVORCE_CERTIFICATE_REQUIRED";

    RELATIVES.forEach((p) => {
      if (!isRelativeVisible(p, form)) return;
      const alive = form[`${p}Alive`];
      if (!alive) {
        e[`${p}Alive`] = "FAMILY_ALIVE_REQUIRED";
        return;
      }

      const first = form[`${p}FirstName`]?.trim();
      const last = form[`${p}LastName`]?.trim();
      if (!first) e[`${p}FirstName`] = "FAMILY_FIRST_NAME_REQUIRED";
      else if (!NAME_REGEX.test(first)) e[`${p}FirstName`] = "FAMILY_NAME_INVALID";
      if (last && !NAME_REGEX.test(last)) e[`${p}LastName`] = "FAMILY_NAME_INVALID";

      if (isYes(alive)) {
        const aadhaar = form[`${p}Aadhaar`];
        if (!aadhaar) e[`${p}Aadhaar`] = "FAMILY_AADHAAR_REQUIRED";
      } else {
        const death = form[`${p}DeathDate`];
        if (!death) e[`${p}DeathDate`] = "FAMILY_DEATH_DATE_REQUIRED";
        else if (death > maxDate) e[`${p}DeathDate`] = "FAMILY_DEATH_DATE_FUTURE";
        if (!form[`${p}DeathCertificate`]) e[`${p}DeathCertificate`] = "FAMILY_DEATH_CERTIFICATE_REQUIRED";
      }
    });

    getDuplicateAadhaarFields(form).forEach((field) => (e[field] = "FAMILY_AADHAAR_DUPLICATE"));

    // Address & Electricity are collected only for the HOF's own form
    if (!hideAddressElectricity) {
      // Address validations
      if (!form.addressHouseNo?.trim()) e.addressHouseNo = "FAMILY_HOUSE_NO_REQUIRED";
      if (!form.addressStreetName?.trim()) e.addressStreetName = "FAMILY_STREET_NAME_REQUIRED";
      if (!form.addressLine1?.trim()) e.addressLine1 = "FAMILY_ADDRESS_LINE1_REQUIRED";
      if (!form.addressLine2?.trim()) e.addressLine2 = "FAMILY_ADDRESS_LINE2_REQUIRED";
      if (!form.addressCity) e.addressCity = "FAMILY_CITY_REQUIRED";
      if (!form.addressLocality) e.addressLocality = "FAMILY_LOCALITY_REQUIRED";
      if (!form.addressPincode) e.addressPincode = "FAMILY_PINCODE_REQUIRED";
      else if (!PINCODE_REGEX.test(form.addressPincode)) e.addressPincode = "FAMILY_PINCODE_INVALID";
      if (!form.ownProperty) e.ownProperty = "FAMILY_OWN_PROPERTY_REQUIRED";
      if (!form.addressProof) e.addressProof = "FAMILY_ADDRESS_PROOF_REQUIRED";

      // Electricity validations
      if (!form.electricityConsumerNo?.trim()) e.electricityConsumerNo = "FAMILY_CONSUMER_NO_REQUIRED";
      else if (!CONSUMER_NO_REGEX.test(form.electricityConsumerNo.trim())) e.electricityConsumerNo = "FAMILY_CONSUMER_NO_INVALID";
      if (!form.electricityProvider?.trim()) e.electricityProvider = "FAMILY_PROVIDER_REQUIRED";
      if (!form.propertyOwnership) e.propertyOwnership = "FAMILY_PROPERTY_OWNERSHIP_REQUIRED";
      if (isRented(form.propertyOwnership) && !form.electricityConsumeFrom) {
        e.electricityConsumeFrom = "FAMILY_CONSUME_FROM_REQUIRED";
      }
    }

    return e;
  };

  const isFormComplete = Object.keys(collectErrors()).length === 0;
  const mandatoryFieldsRemaining = new Set([
    ...Object.keys(collectErrors()),
    ...Object.entries(apiValidationErrors)
      .filter(([, validation]) => validation?.status === "invalid")
      .map(([field]) => field),
  ]).size;

  const validateForm = () => {
    const next = collectErrors();
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const compilePayload = () => {
    const payload = { ...form };

    RELATIVES.forEach((p) => {
      if (!isRelativeVisible(p, form)) {
        RELATIVE_FIELDS.forEach((k) => {
          payload[`${p}${k}`] = blankFor(`${p}${k}`);
        });
        return;
      }
      const alive = form[`${p}Alive`];
      if (!isYes(alive)) payload[`${p}Aadhaar`] = "";
      if (!isNo(alive)) {
        payload[`${p}DeathDate`] = "";
        payload[`${p}DeathCertificate`] = null;
      }
    });

    ["fatherFirstName", "fatherLastName", "motherFirstName", "motherLastName", "spouseFirstName", "spouseLastName"].forEach((k) => {
      payload[k] = (payload[k] || "").trim();
    });

    if (!isRented(form.propertyOwnership)) payload.electricityConsumeFrom = null;
    if (!isDivorced(form.maritalStatus)) payload.divorceCertificate = null;

    if (hideAddressElectricity) {
      [...ADDRESS_FIELDS_LIST, ...ELECTRICITY_FIELDS_LIST].forEach((k) => {
        payload[k] = blankFor(k);
      });
    }

    return payload;
  };

  const handleNext = async () => {
    if (isViewMode) {
      onSelect(config.key, compilePayload());
      return;
    }
    if (!validateForm()) {
      setToast({ error: true, label: t("PLEASE_FILL_MANDATORY_FIELDS"), id: Date.now() });
      return;
    }

    const aadhaarFields = RELATIVES
      .filter((prefix) => isRelativeVisible(prefix, form) && isYes(form[`${prefix}Alive`]))
      .map((prefix) => ({ field: `${prefix}Aadhaar`, value: form[`${prefix}Aadhaar`] }));
    setApiValidationErrors({});
    setValidatingAadhaar(true);
    try {
      const validationResults = await Promise.all(aadhaarFields.map(({ field, value }) => validateAadhaar(field, value)));
      const aadhaarErrors = validationResults.filter(({ status }) => status === "invalid");
      if (aadhaarErrors.length) {
        return;
      }
      onSelect(config.key, compilePayload());
    } finally {
      setValidatingAadhaar(false);
    }
  };

  const duplicateAadhaarFields = getDuplicateAadhaarFields(form);
  const relativeProps = {
    form,
    errors,
    apiValidationErrors,
    duplicateAadhaarFields,
    setField,
    t,
    disabled: isViewMode,
    maxDate,
    stateId,
  };

  return (
    <React.Fragment>
      <FormStep
        config={{
          ...config,
          texts: {
            ...config?.texts,
            header: config?.texts?.header || "FAMILY_DETAILS_HEADER",
            submitBarLabel: isViewMode ? "COMMON_NEXT" : config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT",
          },
        }}
        onSelect={handleNext}
        isDisabled={
          isViewMode
            ? false
            : !isFormComplete || validatingAadhaar || Object.values(apiValidationErrors).some(({ status }) => status === "loading")
        }
        submitBarNote={<MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />}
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
          {isDivorced(form.maritalStatus) && (
            <DocumentUploadCard
              label={t("FAMILY_DIVORCE_CERTIFICATE")}
              required
              showTypeSelector={false}
              file={form.divorceCertificate}
              onFileChange={(f) => setField("divorceCertificate", f)}
              error={errors.divorceCertificate}
              t={t}
              stateId={stateId}
              disabled={isViewMode}
              showMandatoryFieldsNote
            />
          )}

          {isRelativeVisible("spouse", form) && <RelativeFields prefix="spouse" {...relativeProps} />}

          {/* Address & Electricity: only when the HOF is filling their own details */}
          {!hideAddressElectricity && (
            <>
              <SectionHeader title={t("FAMILY_ADDRESS_DETAILS_HEADER")} tooltip={t("FAMILY_ADDRESS_TOOLTIP")} />
              <AddressSection
                form={form}
                errors={errors}
                setField={setField}
                t={t}
                disabled={isViewMode}
                allCities={allCities}
                structuredLocalities={structuredLocalities}
                stateId={stateId}
              />

              <SectionHeader title={t("FAMILY_ELECTRICITY_DETAILS_HEADER")} />
              <ElectricitySection
                form={form}
                errors={errors}
                setField={setField}
                t={t}
                disabled={isViewMode}
                ownerShipOptions={PROPERTY_OWNERSHIP_OPTIONS}
                consumptionForm={ELECTRICITY_CONSUME_FROM_OPTIONS}
                stateId={stateId}
              />
            </>
          )}
        </div>
      </FormStep>

      {toast && (
        <div className="profile-toast-container">
          <Toast key={toast.id} error={toast.error} label={toast.label} duration={4000} onClose={() => setToast(null)} />
        </div>
      )}
    </React.Fragment>
  );
};

export default FamilyDetails;
