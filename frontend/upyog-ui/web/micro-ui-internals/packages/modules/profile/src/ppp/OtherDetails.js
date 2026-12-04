import React, { useState, useEffect } from "react";
import { useSearchParams } from "react-router-dom";
import { Dropdown, FormStep, TextInput } from "@nudmcdgnpm/digit-ui-react-components";
import { FormField } from "../utils";
import { formatMasterOptions } from "../utils";

/**
 * OtherDetails — Step ("Other Details") of the Create Family flow (PPP).
 *
 * Sections:
 *  1. Agriculture Property Details
 *       Do you own agricultural land?* -> Yes -> Is land located in State?* -> District*, Block/Town*,
 *       Ward/Village*, Unit of land* (shown only after the state question is answered; No clears everything)
 *  2. Education Details
 *       Highest Education Qualification*, Passing Year (optional, year dropdown),
 *       Bank Account?* -> Yes -> Bank Account Number*, IFSC Code*, Branch Name*
 *
 * How it works:
 *  - Same step contract as CreateProfile: props `{ t, config, onSelect, formData }`,
 *    prefills from `formData[config.key]` and returns everything as ONE object via `onSelect(config.key, form)`.
 *  - Dropdown values are stored as option objects ({ code, name | i18nKey }), so payload builders should read `.code`.
 *  - Bank fields are cleared when "Bank Account" is No; land fields are cleared when the parent answer changes.
 *  - Account number: 9–18 digits. IFSC: 11 chars (AAAA0XXXXXX), auto-uppercased.
 *  - Branch Name is auto-filled from the IFSC (public ifsc.razorpay.com lookup, aborted on re-type) and read-only;
 *    it becomes editable only if the lookup service is unreachable. An unknown IFSC shows an inline error.
 *  - "Save & Next" stays disabled until all mandatory visible fields are valid (collectErrors).
 *  - `?mode=view` or `config.isViewMode` renders everything read-only.
 *
 */

const YES_NO_OPTIONS = [
  { code: "YES", name: "Yes" },
  { code: "NO", name: "No" },
];

const IFSC_REGEX = /^[A-Z]{4}0[A-Z0-9]{6}$/;
const ACCOUNT_NUMBER_REGEX = /^\d{9,18}$/;
const MIN_PASSING_YEAR = 1950;
const LAND_AREA_REGEX = /^\d+(\.\d{1,2})?$/;
const ACCOUNT_HOLDER_NAME_REGEX = /^[A-Za-z][A-Za-z .'-]{1,59}$/;
// Current year down to MIN_PASSING_YEAR, newest first
const YEAR_OPTIONS = Array.from({ length: new Date().getFullYear() - MIN_PASSING_YEAR + 1 }, (_, i) => {
  const year = String(new Date().getFullYear() - i);
  return { code: year, name: year };
});

/**
 * Looks up the branch name for an IFSC code.
 * Returns the branch name, or null when the IFSC does not exist (404). Throws on network / server errors.
 */
const fetchBranchByIfsc = async (ifsc, signal) => {
  if (!IFSC_REGEX.test(ifsc)) {
    throw new Error("INVALID_IFSC");
  }
  const res = await fetch(`https://ifsc.razorpay.com/${ifsc}`, { signal });
  if (res.status === 404) return null;
  if (!res.ok) {
    throw new Error("IFSC_LOOKUP_FAILED");
  }
  const data = await res.json();
  return {
    branchName: data?.BRANCH || "",
    bankName: data?.BANK || "",
  };
};

const OtherDetails = ({ t, config, onSelect, formData }) => {
  const [searchParams] = useSearchParams();
  const stateId = Digit.ULBService.getStateId();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const [form, setForm] = useState({
    ownsAgriculturalLand: saved.ownsAgriculturalLand || null,
    landLocatedInState: saved.landLocatedInState || null,
    district: saved.district || null,
    // blockTown: saved.blockTown || null,
    wardVillage: saved.wardVillage || null,
    landUnit: saved.landUnit || null,
    landArea: saved.landArea || "",
    highestEducation: saved.highestEducation || null,
    passingYear: saved.passingYear || null,
    hasBankAccount: saved.hasBankAccount || null,
    bankAccountNumber: saved.bankAccountNumber || "",
    accountHolderName: saved.accountHolderName || "",
    bankName: saved.bankName || "",
    ifscCode: saved.ifscCode || "",
    branchName: saved.branchName || "",
  });
  const [errors, setErrors] = useState({});
  // IDLE | LOADING | FOUND | NOT_FOUND | ERROR (ERROR = lookup service unreachable, branch name becomes editable)
  const [ifscStatus, setIfscStatus] = useState("IDLE");

  const updateField = (field, value) => {
    setForm((previous) => ({ ...previous, [field]: value }));
    setErrors((previous) => ({ ...previous, [field]: null }));
  };

  const { data: familyDetails = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [{ name: "EducationDetails" }, { name: "Districts" }, { name: "Village" }, { name: "LandUnits" }],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          EducationDetails: formatMasterOptions(family.EducationDetails),
          Village: formatMasterOptions(family.Village),
          Districts: formatMasterOptions(family.Districts),
          LandUnits: formatMasterOptions(family.LandUnits),
        };
      },
    },
  );
  const {
    EducationDetails: EDUCATION_OPTIONS = [],
    Village: VILLAGE_OPTIONS = [],
    Districts: districtOptions = [],
    LandUnits: LandUnits = [],
  } = familyDetails;

  const showAgriculturalDetails = form.ownsAgriculturalLand?.code === "YES";
  const showLandLocation = showAgriculturalDetails && !!form.landLocatedInState;
  const showBankDetails = form.hasBankAccount?.code === "YES";
  const isBelow10th = form.highestEducation?.code === "BELOW_10TH";

  // filter village options based on selected district, if any
  const filteredVillageOptions = form.district ? VILLAGE_OPTIONS.filter((village) => village.Districts === form.district.code) : [];

  // Auto-fill Branch Name as soon as a valid 11-character IFSC is entered
  useEffect(() => {
    if (!showBankDetails || !IFSC_REGEX.test(form.ifscCode)) {
      setIfscStatus("IDLE");
      return undefined;
    }
    const controller = new AbortController();
    setIfscStatus("LOADING");
    fetchBranchByIfsc(form.ifscCode, controller.signal)
      .then((result) => {
        if (result === null) {
          setIfscStatus("NOT_FOUND");
          setForm((previous) => ({...previous, branchName: "", bankName: ""}));
        } else {
          setIfscStatus("FOUND");
          setForm((previous) => ({...previous, branchName: result.branchName, bankName: result.bankName}));
        }
      })
      .catch((err) => {
        if (err?.name !== "AbortError") {
          setIfscStatus("ERROR");
        }
      });
    return () => controller.abort();
  }, [form.ifscCode, showBankDetails]);

  // Pure: collects every validation error for the current values (does not touch state)
  const collectErrors = () => {
    const nextErrors = {};
    if (!form.ownsAgriculturalLand) nextErrors.ownsAgriculturalLand = "CORE_COMMON_REQUIRED_ERRMSG";
    if (showAgriculturalDetails) {
      if (!form.landLocatedInState) nextErrors.landLocatedInState = "CORE_COMMON_REQUIRED_ERRMSG";
      if (showLandLocation) {
        if (!form.district) nextErrors.district = "CORE_COMMON_REQUIRED_ERRMSG";
        // if (!form.blockTown) nextErrors.blockTown = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.wardVillage) nextErrors.wardVillage = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.landUnit) nextErrors.landUnit = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.landArea) nextErrors.landArea = "CORE_COMMON_REQUIRED_ERRMSG";
        else if (!LAND_AREA_REGEX.test(form.landArea) || Number(form.landArea) <= 0) nextErrors.landArea = "PROFILE_INVALID_LAND_AREA";
      }
    }
    if (!form.highestEducation) nextErrors.highestEducation = "CORE_COMMON_REQUIRED_ERRMSG";
    if (form.highestEducation && !isBelow10th && !form.passingYear) nextErrors.passingYear = "CORE_COMMON_REQUIRED_ERRMSG";
    if (!form.hasBankAccount) nextErrors.hasBankAccount = "CORE_COMMON_REQUIRED_ERRMSG";
    if (showBankDetails) {
      if (!form.bankName?.trim()) nextErrors.bankName = "CORE_COMMON_REQUIRED_ERRMSG";
      if (!form.accountHolderName?.trim()) nextErrors.accountHolderName = "CORE_COMMON_REQUIRED_ERRMSG";
      else if (!ACCOUNT_HOLDER_NAME_REGEX.test(form.accountHolderName.trim())) nextErrors.accountHolderName = "PROFILE_INVALID_ACCOUNT_HOLDER_NAME";
      if (!form.bankAccountNumber) nextErrors.bankAccountNumber = "CORE_COMMON_REQUIRED_ERRMSG";
      else if (!ACCOUNT_NUMBER_REGEX.test(form.bankAccountNumber)) nextErrors.bankAccountNumber = "PROFILE_INVALID_ACCOUNT_NUMBER";

      if (!form.ifscCode) nextErrors.ifscCode = "CORE_COMMON_REQUIRED_ERRMSG";
      else if (!IFSC_REGEX.test(form.ifscCode)) nextErrors.ifscCode = "PROFILE_INVALID_IFSC";
      else if (ifscStatus === "NOT_FOUND") nextErrors.ifscCode = "PROFILE_IFSC_NOT_FOUND";

      // Empty while the lookup is running (or after a failed lookup until typed manually)
      if (!form.branchName?.trim()) nextErrors.branchName = "CORE_COMMON_REQUIRED_ERRMSG";
    }
    return nextErrors;
  };

  const isFormComplete = Object.keys(collectErrors()).length === 0;

  const validate = () => {
    const nextErrors = collectErrors();
    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleNext = () => {
    if (isViewMode || validate()) {
      onSelect(config.key, form);
    }
  };

  return (
    <FormStep
      config={{
        ...config,
        texts: {
          ...config?.texts,
          submitBarLabel: isViewMode ? "COMMON_NEXT" : config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT",
        },
      }}
      onSelect={handleNext}
      isDisabled={isViewMode ? false : !isFormComplete}
      t={t}
    >
      <div className="rural-property-section">
        <div className="rural-property-section-title">{t("PROFILE_AGRICULTURE_PROPERTY_DETAILS")}</div>
        <div className="profile-grid-3col">
          <FormField label={t("PROFILE_OWN_AGRICULTURAL_LAND")} required error={errors.ownsAgriculturalLand} t={t}>
            <Dropdown
              selected={form.ownsAgriculturalLand}
              select={(value) => {
                updateField("ownsAgriculturalLand", value);
                if (value?.code === "NO") {
                  setForm((previous) => ({
                    ...previous,
                    ownsAgriculturalLand: value,
                    landLocatedInState: null,
                    district: null,
                    // blockTown: null,
                    wardVillage: null,
                    landUnit: null,
                    landArea: "",
                  }));
                }
              }}
              option={YES_NO_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {showAgriculturalDetails && (
            <FormField label={t("PROFILE_AGRICULTURAL_LAND_IN_STATE")} required error={errors.landLocatedInState} t={t}>
              <Dropdown
                selected={form.landLocatedInState}
                select={(value) => {
                  setForm((previous) => ({
                    ...previous,
                    landLocatedInState: value,
                    district: null,
                    // blockTown: null,
                    wardVillage: null,
                    landUnit: null,
                    landArea: "",
                  }));
                  setErrors((previous) => ({
                    ...previous,
                    landLocatedInState: null,
                    district: null,
                    // blockTown: null,
                    wardVillage: null,
                    landUnit: null,
                    landArea: null,
                  }));
                }}
                option={YES_NO_OPTIONS}
                optionKey="name"
                t={t}
                placeholder={t("SELECT")}
                disable={isViewMode}
              />
            </FormField>
          )}

          {showLandLocation && (
            <>
              <FormField label={t("PROFILE_DISTRICT")} required error={errors.district} t={t}>
                <Dropdown
                  selected={form.district}
                  select={(value) => {
                    setForm((previous) => ({
                      ...previous,
                      district: value,
                      wardVillage: null,
                    }));

                    setErrors((previous) => ({
                      ...previous,
                      district: null,
                      wardVillage: null,
                    }));
                  }}
                  option={districtOptions}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              <FormField label={t("PROFILE_WARD_VILLAGE")} required error={errors.wardVillage} t={t}>
                <Dropdown
                  selected={form.wardVillage}
                  select={(value) => updateField("wardVillage", value)}
                  option={filteredVillageOptions}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode || !form.district}
                />
              </FormField>
              <FormField label={t("PROFILE_UNIT_OF_LAND")} required error={errors.landUnit} t={t}>
                <Dropdown
                  selected={form.landUnit}
                  select={(value) => updateField("landUnit", value)}
                  option={LandUnits}
                  optionKey="i18nKey"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              <FormField label={t("PROFILE_LAND_AREA")} required error={errors.landArea} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  inputmode="numeric"
                  name="landArea"
                  value={form.landArea}
                  placeholder={t("PROFILE_LAND_AREA")}
                  inputMode="decimal"
                  maxLength={10}
                  onChange={(e) => {
                    const cleaned = e.target.value.replace(/[^\d.]/g, "");
                    const [whole, ...rest] = cleaned.split(".");
                    updateField("landArea", rest.length ? `${whole}.${rest.join("").slice(0, 2)}` : whole);
                  }}
                  disable={isViewMode}
                />
              </FormField>
            </>
          )}
        </div>
      </div>

      <div className="rural-property-section">
        <div className="rural-property-section-title">{t("PROFILE_EDUCATION_DETAILS")}</div>
        <div className="profile-grid-3col">
          <FormField label={t("PROFILE_HIGHEST_EDUCATION")} required error={errors.highestEducation} t={t}>
            <Dropdown
              selected={form.highestEducation}
              select={(value) => {
                const below10th = value?.code === "BELOW_10TH";
                setForm((previous) => ({
                  ...previous,
                  highestEducation: value,
                  ...(below10th && { passingYear: null }),
                }));
                setErrors((previous) => ({
                  ...previous,
                  highestEducation: null,
                  ...(below10th && { passingYear: null }),
                }));
              }}
              option={EDUCATION_OPTIONS}
              optionKey="i18nKey"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
              optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
            />
          </FormField>

          <FormField label={t("PROFILE_EDUCATION_PASSING_YEAR")} required={!isBelow10th} error={errors.passingYear} t={t}>
            <Dropdown
              selected={form.passingYear}
              select={(value) => updateField("passingYear", value)}
              option={YEAR_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode || isBelow10th}
              optionCardStyles={{ maxHeight: "180px", overflowY: "auto" }}
            />
          </FormField>

          <FormField label={t("PROFILE_HAS_BANK_ACCOUNT")} required error={errors.hasBankAccount} t={t}>
            <Dropdown
              selected={form.hasBankAccount}
              select={(value) => {
                setForm((previous) => ({
                  ...previous,
                  hasBankAccount: value,
                  ...(value?.code === "NO" && { bankAccountNumber: "", accountHolderName: "", bankName: "", ifscCode: "", branchName: "" }),
                }));
                setErrors((previous) => ({
                  ...previous,
                  hasBankAccount: null,
                  accountHolderName: null,
                  bankName: null,
                  bankAccountNumber: null,
                  ifscCode: null,
                  branchName: null,
                }));
              }}
              option={YES_NO_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {showBankDetails && (
            <>
              <FormField label={t("PROFILE_BANK_ACCOUNT_NUMBER")} required error={errors.bankAccountNumber} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name="bankAccountNumber"
                  value={form.bankAccountNumber}
                  placeholder={t("PROFILE_BANK_ACCOUNT_NUMBER")}
                  inputMode="numeric"
                  maxLength={18}
                  onChange={(e) => updateField("bankAccountNumber", e.target.value.replace(/\D/g, "").slice(0, 18))}
                  disable={isViewMode}
                />
              </FormField>

              <FormField
                label={t("PROFILE_IFSC_CODE")}
                required
                error={errors.ifscCode || (ifscStatus === "NOT_FOUND" ? "PROFILE_IFSC_NOT_FOUND" : null)}
                t={t}
              >
                <TextInput
                  t={t}
                  type="text"
                  name="ifscCode"
                  value={form.ifscCode}
                  placeholder="ABCD0123456"
                  maxLength={11}
                  onChange={(e) => {
                    const ifscCode = e.target.value
                      .toUpperCase()
                      .replace(/[^A-Z0-9]/g, "")
                      .slice(0, 11);
                    // Branch name belongs to the previous IFSC, so clear it; the effect refills it once the IFSC is valid
                    setForm((previous) => ({ ...previous, ifscCode, branchName: "" }));
                    setErrors((previous) => ({ ...previous, ifscCode: null, branchName: null }));
                  }}
                  disable={isViewMode}
                />
              </FormField>

              <FormField label={t("PROFILE_BRANCH_NAME")} required error={errors.branchName} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name="branchName"
                  value={form.branchName}
                  placeholder={t("PROFILE_BRANCH_NAME")}
                  onChange={(e) => updateField("branchName", e.target.value)}
                  // Pre-filled from IFSC; editable only if the lookup service could not be reached
                  disable={isViewMode || ifscStatus !== "ERROR"}
                />
              </FormField>
              <FormField label={t("PROFILE_ACCOUNT_HOLDER_NAME")} required error={errors.accountHolderName} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name="accountHolderName"
                  value={form.accountHolderName}
                  placeholder={t("PROFILE_ACCOUNT_HOLDER_NAME")}
                  maxLength={60}
                  onChange={(e) => updateField("accountHolderName", e.target.value.replace(/[^A-Za-z .'-]/g, ""))}
                  disable={isViewMode}
                />
              </FormField>

              <FormField label={t("PROFILE_BANK_NAME")} required error={errors.bankName} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name="bankName"
                  value={form.bankName}
                  placeholder={t("PROFILE_BANK_NAME")}
                  maxLength={100}
                  onChange={(e) => updateField("bankName", e.target.value)}
                  disable={isViewMode}
                />
              </FormField>
            </>
          )}
        </div>
      </div>
    </FormStep>
  );
};

export default OtherDetails;
