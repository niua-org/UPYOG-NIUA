import React, { useState, useEffect, useMemo } from "react";
import { useSearchParams } from "react-router-dom";
import { Dropdown, FormStep, TextInput, DeleteIcon } from "@nudmcdgnpm/digit-ui-react-components";
import { FormField } from "../utils";
import { formatMasterOptions } from "../utils";
import MandatoryFieldsNote from "../utils/MandatoryFieldsNote";

/**
 * OtherDetails — Other Details step of the Create Family flow (PPP).
 *
 * Sections:
 *  1. Agriculture Property Details
 *       Do you own agricultural land?* -> Yes -> each entry starts with its locality type
 *       (Urban/Rural), followed by in-state, district, ward/village, unit, and area fields.
 *       "+ Add More Agriculture Land" is available after the current entry is complete
 *       and appends a blank entry below it without removing completed entries.
 *       Entries can be removed individually while retaining at least one entry.
 *  2. Education Details
 *       Highest Education Qualification*, Passing Year (optional when BELOW_10TH),
 *       Bank Account?* -> Yes -> Bank Account Number*, IFSC Code*, Branch Name*, Account Holder Name*, Bank Name*
 *
 * Data and validation:
 *  - Prefills from `formData[config.key]` and returns the step data through `onSelect`.
 *  - Agriculture parcels and their locality types are stored in the `agricultureList` array.
 *  - Dropdown values stored as option objects ({ code, name | i18nKey }); payload builders read `.code`.
 *  - Bank fields cleared when "Bank Account" is No; land list reset when ownsAgriculturalLand → No.
 *  - Account number: 9–18 digits. IFSC: 11 chars (AAAA0XXXXXX), auto-uppercased.
 *  - Branch Name auto-filled from IFSC (ifsc.razorpay.com); editable only if lookup unreachable.
 *  - "Save & Next" is disabled until all mandatory visible fields are valid.
 *  - The Save & Next action also displays the count of remaining mandatory fields.
 *  - `?mode=view` or `config.isViewMode` renders everything read-only.
 *
 * @param {Object} props
 * @param {Function} props.t - Translation function.
 * @param {Object} props.config - Wizard step configuration, including its data key.
 * @param {Function} props.onSelect - Saves the step data and advances the wizard.
 * @param {Object} props.formData - Existing step data used to initialize the form.
 * @returns {React.ReactElement} Other Details form step.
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

const YEAR_OPTIONS = Array.from({ length: new Date().getFullYear() - MIN_PASSING_YEAR + 1 }, (_, i) => {
  const year = String(new Date().getFullYear() - i);
  return { code: year, name: year };
});

/**
 * Looks up the branch name for an IFSC code.
 * Returns the branch name, or null when the IFSC does not exist (404). Throws on network / server errors.
 */
const fetchBranchByIfsc = async (ifsc, signal) => {
  if (!IFSC_REGEX.test(ifsc)) throw new Error("INVALID_IFSC");
  const res = await fetch(`https://ifsc.razorpay.com/${ifsc}`, { signal });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error("IFSC_LOOKUP_FAILED");
  const data = await res.json();
  return { branchName: data?.BRANCH || "", bankName: data?.BANK || "" };
};

// Helper to create a blank agriculture land entry
const createBlankLand = () => ({
  id: `land-${Date.now()}-${Math.random().toString(36).substr(2, 4)}`,
  localityType: null,
  landLocatedInState: null,
  district: null,
  wardVillage: null,
  landUnit: null,
  landArea: "",
});

const OtherDetails = ({ t, config, onSelect, formData }) => {
  const [searchParams] = useSearchParams();
  const stateId = Digit.ULBService.getStateId();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};

  // Non-agriculture form fields
  const [form, setForm] = useState({
    ownsAgriculturalLand: saved.ownsAgriculturalLand || null,
    agricultureLocalityType: saved.agricultureLocalityType ||
      saved.agricultureList?.[0]?.localityType ||
      null,
    highestEducation: saved.highestEducation || null,
    passingYear: saved.passingYear || null,
    hasBankAccount: saved.hasBankAccount || null,
    bankAccountNumber: saved.bankAccountNumber || "",
    accountHolderName: saved.accountHolderName || "",
    bankName: saved.bankName || "",
    ifscCode: saved.ifscCode || "",
    branchName: saved.branchName || "",
  });

  // Agriculture land list — restore from saved.agricultureList or migrate from old flat fields
  const [agricultureList, setAgricultureList] = useState(() => {
    if (Array.isArray(saved.agricultureList) && saved.agricultureList.length > 0) {
      return saved.agricultureList.map((land, idx) => ({
        ...land,
        localityType: land.localityType || (idx === 0 ? saved.agricultureLocalityType : null),
      }));
    }
    // backward-compat: old flat fields → single entry
    if (saved.landLocatedInState || saved.district || saved.wardVillage) {
      return [{
        id: "land-initial",
        localityType: saved.agricultureLocalityType || null,
        landLocatedInState: saved.landLocatedInState || null,
        district: saved.district || null,
        wardVillage: saved.wardVillage || null,
        landUnit: saved.landUnit || null,
        landArea: saved.landArea || "",
      }];
    }
    return [{
      ...createBlankLand(),
      localityType: saved.agricultureLocalityType || null,
    }];
  });

  const [landErrors, setLandErrors] = useState({});
  const [errors, setErrors] = useState({});
  const [ifscStatus, setIfscStatus] = useState("IDLE");

  const updateField = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setErrors((prev) => ({ ...prev, [field]: null }));
  };

  // Update a single land entry by stable id
  const updateLandById = (id, patch) => {
    if (isViewMode) return;
    setAgricultureList((prev) => prev.map((l) => (l.id === id ? { ...l, ...patch } : l)));
  };

  const handleAddLand = () => {
    const lastLand = agricultureList[agricultureList.length - 1];
    if (isViewMode || !ownsAgriculturalLand || !lastLand || Object.keys(collectLandErrors(lastLand)).length) return;
    setAgricultureList((prev) => [...prev, createBlankLand()]);
    setLandErrors({});
  };

  const handleRemoveLand = (id) => {
    if (isViewMode || agricultureList.length <= 1) return;
    const remainingLand = agricultureList.filter((l) => l.id !== id);
    setAgricultureList(remainingLand);
    setForm((prev) => ({
      ...prev,
      agricultureLocalityType: remainingLand[0]?.localityType || null,
    }));
    setLandErrors((prev) => {
      const next = { ...prev };
      delete next[id];
      return next;
    });
  };

  const { data: familyDetails = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [{ name: "EducationDetails" }, { name: "Districts" }, { name: "Village" }, { name: "LandUnits" }, { name: "LocalityType" }],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          EducationDetails: formatMasterOptions(family.EducationDetails),
          Village: formatMasterOptions(family.Village),
          Districts: formatMasterOptions(family.Districts),
          LandUnits: formatMasterOptions(family.LandUnits),
          LocalityType: formatMasterOptions(family.LocalityType).filter((option) => option.active !== "false"),
        };
      },
    },
  );
  const {
    EducationDetails: EDUCATION_OPTIONS = [],
    Village: VILLAGE_OPTIONS = [],
    Districts: districtOptions = [],
    LandUnits: LandUnits = [],
    LocalityType: localityTypeOptions = [],
  } = familyDetails;

  const ownsAgriculturalLand = form.ownsAgriculturalLand?.code === "YES";
  const showBankDetails = form.hasBankAccount?.code === "YES";
  const isBelow10th = form.highestEducation?.code === "BELOW_10TH";

  // IFSC auto-fill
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
          setForm((prev) => ({ ...prev, branchName: "", bankName: "" }));
        } else {
          setIfscStatus("FOUND");
          setForm((prev) => ({ ...prev, branchName: result.branchName, bankName: result.bankName }));
        }
      })
      .catch((err) => { if (err?.name !== "AbortError") setIfscStatus("ERROR"); });
    return () => controller.abort();
  }, [form.ifscCode, showBankDetails]);

  // Validate a single land entry — returns error map for that entry
  const collectLandErrors = (land) => {
    const e = {};
    if (!land.localityType) {
      e.localityType = "CORE_COMMON_REQUIRED_ERRMSG";
      return e;
    }
    if (!land.landLocatedInState) e.landLocatedInState = "CORE_COMMON_REQUIRED_ERRMSG";
    if (land.landLocatedInState?.code === "YES") {
      if (!land.district) e.district = "CORE_COMMON_REQUIRED_ERRMSG";
      if (!land.wardVillage) e.wardVillage = "CORE_COMMON_REQUIRED_ERRMSG";
      if (!land.landUnit) e.landUnit = "CORE_COMMON_REQUIRED_ERRMSG";
      if (!land.landArea) e.landArea = "CORE_COMMON_REQUIRED_ERRMSG";
      else if (!LAND_AREA_REGEX.test(land.landArea) || Number(land.landArea) <= 0) e.landArea = "PROFILE_INVALID_LAND_AREA";
    }
    return e;
  };

  const collectErrors = () => {
    const nextErrors = {};
    if (!form.ownsAgriculturalLand) nextErrors.ownsAgriculturalLand = "CORE_COMMON_REQUIRED_ERRMSG";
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
      if (!form.branchName?.trim()) nextErrors.branchName = "CORE_COMMON_REQUIRED_ERRMSG";
    }
    return nextErrors;
  };

  // All land entries valid?
  const allLandValid = useMemo(() => {
    if (!ownsAgriculturalLand) return true;
    return agricultureList.every((land) => Object.keys(collectLandErrors(land)).length === 0);
  }, [agricultureList, ownsAgriculturalLand]);

  const isFormComplete = Object.keys(collectErrors()).length === 0 && allLandValid;
  const mandatoryFieldsRemaining =
    Object.keys(collectErrors()).length +
    (ownsAgriculturalLand
      ? agricultureList.reduce((count, land) => count + Object.keys(collectLandErrors(land)).length, 0)
      : 0);

  const validate = () => {
    const nextErrors = collectErrors();
    setErrors(nextErrors);
    // Validate each land entry and collect per-id errors
    const nextLandErrors = {};
  if (ownsAgriculturalLand) {
    agricultureList.forEach((land) => {
      const e = collectLandErrors(land);
      if (Object.keys(e).length > 0) nextLandErrors[land.id] = e;
    });
  }
    setLandErrors(nextLandErrors);
    return Object.keys(nextErrors).length === 0 && Object.keys(nextLandErrors).length === 0;
  };


  const handleNext = () => {
    if (isViewMode || validate()) {
      onSelect(config.key, {
        ...form,
        agricultureList: ownsAgriculturalLand ? agricultureList : [],
      });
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
      submitBarNote={<MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />}
      t={t}
    >
      <div className="rural-property-section">
        <div className="rural-property-section-title">{t("PROFILE_AGRICULTURE_PROPERTY_DETAILS")}</div>
        <div className="profile-grid-3col">
          <FormField label={t("PROFILE_OWN_AGRICULTURAL_LAND")} required error={errors.ownsAgriculturalLand} t={t}>
            <Dropdown
              selected={form.ownsAgriculturalLand}
              select={(value) => {
                setForm((prev) => ({
                  ...prev,
                  ownsAgriculturalLand: value,
                  ...(value?.code === "NO" && { agricultureLocalityType: null }),
                }));
                setErrors((prev) => ({ ...prev, ownsAgriculturalLand: null }));
                if (value?.code === "NO") {
                  setAgricultureList([createBlankLand()]);
                  setLandErrors({});
                }
              }}
              option={YES_NO_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>
        </div>

        {ownsAgriculturalLand && agricultureList.map((land, idx) => {
          const entryErrors = landErrors[land.id] || {};
          const filteredVillageOptions = land.district
            ? VILLAGE_OPTIONS.filter((v) => v.Districts === land.district.code)
            : [];
          const showLandLocation = land.localityType && land.landLocatedInState?.code === "YES";

          return (
            <div key={land.id} className="agriculture-card-container">
              {agricultureList.length > 1 && (
                <div className="agriculture-card-header">
                  <span className="agriculture-card-title">
                    {t("PROFILE_AGRICULTURE_LAND")} {idx + 1}
                  </span>
                  {!isViewMode && (
                    <span
                      className="agriculture-delete-icon"
                      onClick={() => handleRemoveLand(land.id)}
                      role="button"
                      tabIndex={0}
                    >
                      <DeleteIcon fill="#a82227" />
                    </span>
                  )}
                </div>
              )}

        <div className="profile-grid-3col">
          <FormField label={t("AGRICULTURE_LAND_PLACE")} required error={entryErrors.localityType} t={t}>
            <Dropdown
              selected={land.localityType}
              select={(value) => {
                updateLandById(land.id, { localityType: value });
                if (idx === 0) setForm((prev) => ({ ...prev, agricultureLocalityType: value }));
                setLandErrors((prev) => ({
                  ...prev,
                  [land.id]: { ...(prev[land.id] || {}), localityType: null },
                }));
              }}
              option={localityTypeOptions}
              optionKey="i18nKey"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>
          {land.localityType && (
            <>
          <FormField label={t("PROFILE_AGRICULTURAL_LAND_IN_STATE")} required error={entryErrors.landLocatedInState} t={t}>
            <Dropdown
              selected={land.landLocatedInState}
              select={(value) => {
                updateLandById(land.id, {
                  landLocatedInState: value,
                  district: null,
                  wardVillage: null,
                  landUnit: null,
                  landArea: "",
                });
                setLandErrors((prev) => ({
                  ...prev,
                  [land.id]: { ...(prev[land.id] || {}), landLocatedInState: null, district: null, wardVillage: null, landUnit: null, landArea: null },
                }));
              }}
              option={YES_NO_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {showLandLocation && (
            <>
              <FormField label={t("PROFILE_DISTRICT")} required error={entryErrors.district} t={t}>
                <Dropdown
                  selected={land.district}
                  select={(value) => {
                    updateLandById(land.id, { district: value, wardVillage: null });
                    setLandErrors((prev) => ({
                      ...prev,
                      [land.id]: { ...(prev[land.id] || {}), district: null, wardVillage: null },
                    }));
                  }}
                  option={districtOptions}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>

              <FormField label={t("PROFILE_WARD_VILLAGE")} required error={entryErrors.wardVillage} t={t}>
                <Dropdown
                  selected={land.wardVillage}
                  select={(value) => {
                    updateLandById(land.id, { wardVillage: value });
                    setLandErrors((prev) => ({ ...prev, [land.id]: { ...(prev[land.id] || {}), wardVillage: null } }));
                  }}
                  option={filteredVillageOptions}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode || !land.district}
                />
              </FormField>

              <FormField label={t("PROFILE_UNIT_OF_LAND")} required error={entryErrors.landUnit} t={t}>
                <Dropdown
                  selected={land.landUnit}
                  select={(value) => {
                    updateLandById(land.id, { landUnit: value });
                    setLandErrors((prev) => ({ ...prev, [land.id]: { ...(prev[land.id] || {}), landUnit: null } }));
                  }}
                  option={LandUnits}
                  optionKey="i18nKey"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>

              <FormField label={t("PROFILE_LAND_AREA")} required error={entryErrors.landArea} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name={`landArea-${land.id}`}
                  value={land.landArea}
                  placeholder={t("PROFILE_LAND_AREA")}
                  inputMode="decimal"
                  maxLength={10}
                  onChange={(e) => {
                    const cleaned = e.target.value.replace(/[^\d.]/g, "");
                    const [whole, ...rest] = cleaned.split(".");
                    const val = rest.length ? `${whole}.${rest.join("").slice(0, 2)}` : whole;
                    updateLandById(land.id, { landArea: val });
                    setLandErrors((prev) => ({ ...prev, [land.id]: { ...(prev[land.id] || {}), landArea: null } }));
                  }}
                  disable={isViewMode}
                />
              </FormField>
            </>
          )}
            </>
          )}
        </div>
      </div>
    );
        })}

        {/* Add More button — same pattern as VehicleDetails */}
        {ownsAgriculturalLand && !isViewMode && (
          <button
            type="button"
            className="profile-tab profile-tab-active"
            onClick={handleAddLand}
            disabled={!allLandValid}
          >
          {t("PROFILE_ADD_MORE_AGRICULTURE_LAND")}
          </button>
        )}
      </div>

      {/* ── Education & Bank Section ── */}
      <div className="rural-property-section">
        <div className="rural-property-section-title">{t("PROFILE_EDUCATION_DETAILS")}</div>
        <div className="profile-grid-3col">
          <FormField label={t("PROFILE_HIGHEST_EDUCATION")} required error={errors.highestEducation} t={t}>
            <Dropdown
              selected={form.highestEducation}
              select={(value) => {
                const below10th = value?.code === "BELOW_10TH";
                setForm((prev) => ({
                  ...prev,
                  highestEducation: value,
                  ...(below10th && { passingYear: null }),
                }));
                setErrors((prev) => ({
                  ...prev,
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
                setForm((prev) => ({
                  ...prev,
                  hasBankAccount: value,
                  ...(value?.code === "NO" && { bankAccountNumber: "", accountHolderName: "", bankName: "", ifscCode: "", branchName: "" }),
                }));
                setErrors((prev) => ({
                  ...prev,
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
                    const ifscCode = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 11);
                    setForm((prev) => ({ ...prev, ifscCode, branchName: "" }));
                    setErrors((prev) => ({ ...prev, ifscCode: null, branchName: null }));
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
