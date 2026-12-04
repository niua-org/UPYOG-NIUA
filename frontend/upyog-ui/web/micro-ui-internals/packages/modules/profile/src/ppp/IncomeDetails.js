import React, { useState, useEffect } from "react";
import { useSearchParams } from "react-router-dom";
import { FormStep, Dropdown, TextInput, UploadFile, RadioButtons, DeleteIcon } from "@nudmcdgnpm/digit-ui-react-components";
import { TAX_VALIDATORS, FormField, formatMasterOptions } from "../utils";
import DocumentUploadCard from "../utils/DocumentUploadCard";

/**
 * IncomeDetails — Multi-Income Step Component for Create Family / Join Family flow.
 *
 * Features:
 * - Radio selection for "Do you have an income source?" (Yes / No).
 * - Supports adding multiple income entries (no max limit currently; can be capped in future).
 * - "Add More Income" button below income cards.
 * - Individual Delete button for income cards (Income 1 cannot be removed if Yes).
 * - Independent Occupation, Annual Income, Tax ID validation/proof, and Income Proof upload per card.
 * - Keyed by stable `inc.id` (not index) to prevent async upload race conditions.
 */

const fullWidth = { width: "100%" };

const hasValidAnnualIncome = (value) => {
  const amount = Number(value);
  return value !== "" && Number.isFinite(amount) && amount > 0;
};

const createBlankIncome = () => ({
  id: `inc-${Date.now()}-${Math.random().toString(36).substr(2, 4)}`,
  incomeSource: null,
  annualIncome: "",
  hasTaxId: null,
  taxIdType: null,
  taxIdNumber: "",
  taxIdError: null,
  taxIdValidated: false,
  validateStatus: null,
  taxProof: null,
  uploadedTaxProof: null,
  taxProofError: null,
  incomeProofType: null,
  incomeProofFile: null,
});

//TODO: Move these to MDMS in future
const INCOME_SOURCE_OPTIONS = [
  { i18nKey: "PROFILE_INCOME_SOURCE_SALARIED", code: "SALARIED", name: "Salaried" },
  { i18nKey: "PROFILE_INCOME_SOURCE_AGRICULTURE", code: "AGRICULTURE", name: "Agriculture" },
  { i18nKey: "PROFILE_INCOME_SOURCE_DAILY_WAGER", code: "DAILY_WAGER", name: "Daily Wager" },
  { i18nKey: "PROFILE_INCOME_SOURCE_CATTLE", code: "CATTLE", name: "Cattle" },
  { i18nKey: "PROFILE_INCOME_SOURCE_GOVT_PENSION", code: "GOVT_PENSION", name: "Govt Pension" },
  { i18nKey: "PROFILE_INCOME_SOURCE_HONORARIUM", code: "HONORARIUM", name: "Honorarium" },
  { i18nKey: "PROFILE_INCOME_SOURCE_INTEREST", code: "INTEREST", name: "Interest" },
];

const IncomeDetails = ({ t, config, onSelect, formData }) => {
  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const stateId = Digit.ULBService.getStateId();
  const [hasIncomeSource, setHasIncomeSource] = useState(saved.hasIncomeSource || null);

  // Restore from saved.incomeList, or fallback from legacy single-income object
  const [incomeList, setIncomeList] = useState(() => {
    if (Array.isArray(saved.incomeList) && saved.incomeList.length > 0) {
      return saved.incomeList;
    }
    if (saved.annualIncome || saved.incomeSource || saved.taxIdNumber) {
      return [
        {
          id: "inc-initial",
          incomeSource: saved.incomeSource || null,
          annualIncome: saved.annualIncome || "",
          hasTaxId: saved.hasTaxId || (saved.taxIdType ? "Yes" : null),
          taxIdType: saved.taxIdType || null,
          taxIdNumber: saved.taxIdNumber || "",
          taxIdError: null,
          taxIdValidated: saved.taxIdValidated || false,
          validateStatus: saved.taxIdValidated ? "success" : null,
          taxProof: saved.uploadedTaxProof ? { name: t("PROFILE_FILE_UPLOADED") } : null,
          uploadedTaxProof: saved.uploadedTaxProof || null,
          taxProofError: null,
          incomeProofType: saved.incomeProofType || null,
          incomeProofFile: saved.incomeProofFile || null,
        },
      ];
    }
    return [createBlankIncome()];
  });


  // MDMS: Tax ID Types & Income Proof Types
  const { data: incomeMdms = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [{ name: "TaxIdTypes" }, { name: "IncomeProof" }],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          taxIdTypes: formatMasterOptions(family.TaxIdTypes),
          incomeProof: formatMasterOptions(family.IncomeProof),
        };
      },
    }
  );
  const { taxIdTypes: TAX_ID_OPTIONS = [], incomeProof: INCOME_PROOF_OPTIONS = [] } = incomeMdms;


  /* 
    while viewing or editing, if the saved incomeProofType code is 
    no longer in the MDMS options, we need to keep the original value to avoid losing data
  */  
  useEffect(() => {
    if (!INCOME_PROOF_OPTIONS.length) return;
    setIncomeList((prev) =>
      prev.map((inc) => {
        if (!inc.incomeProofType?.code) return inc;
        const matched = INCOME_PROOF_OPTIONS.find((o) => o.code === inc.incomeProofType.code);
        return matched ? { ...inc, incomeProofType: matched } : inc;
      })
    );
  }, [INCOME_PROOF_OPTIONS.length]);


  // Update a single income card safely by stable id
  const updateIncomeById = (id, patch) => {
    if (isViewMode) return;
    setIncomeList((prev) => prev.map((inc) => (inc.id === id ? { ...inc, ...patch } : inc)));
  };

  // Add another income card (no max limit currently; can add max limit condition here later)
  const handleAddIncome = () => {
    if (isViewMode) return;
    setIncomeList((prev) => [...prev, createBlankIncome()]);
  };

  // Remove income card (Income 1 cannot be removed if hasIncomeSource === Yes)
  const handleRemoveIncome = (id) => {
    if (isViewMode || incomeList.length <= 1) return;
    setIncomeList((prev) => prev.filter((inc) => inc.id !== id));
  };


  const handleTaxIdTypeChange = (id, val) => {
    updateIncomeById(id, {
      taxIdType: val,
      taxIdNumber: "",
      taxIdValidated: false,
      validateStatus: null,
      taxIdError: null,
      taxProof: null,
      uploadedTaxProof: null,
      taxProofError: null,
    });
  };

  const handleTaxIdNumberChange = (inc, e) => {
    const val = e.target.value.toUpperCase();
    const maxLen = TAX_VALIDATORS[inc.taxIdType?.code]?.maxLength;
    if (maxLen && val.length > maxLen) return;
    const isValid = TAX_VALIDATORS[inc.taxIdType?.code]?.pattern.test(val);
    updateIncomeById(inc.id, {
      taxIdNumber: val,
      taxIdValidated: false,
      validateStatus: null,
      taxIdError: val && !isValid ? t("PROFILE_INVALID_TAX_ID") : null,
    });
  };

  const handleValidateTaxId = (inc) => {
    if (!inc.taxIdNumber || !inc.taxIdType) return;
    const isValid = TAX_VALIDATORS[inc.taxIdType.code]?.pattern.test(inc.taxIdNumber);
    if (isValid) {
      updateIncomeById(inc.id, {
        taxIdValidated: true,
        validateStatus: "success",
        taxIdError: null,
        taxProof: null,
        uploadedTaxProof: null,
        taxProofError: null,
      });
    } else {
      updateIncomeById(inc.id, {
        taxIdValidated: false,
        validateStatus: "error",
        taxIdError: t("PROFILE_INVALID_TAX_ID"),
      });
    }
  };

  // id captured at call time — index shift during async upload cannot corrupt another card
  const handleTaxProofSelect = (id, e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size >= 5242880) {
      updateIncomeById(id, { taxProofError: t("CS_MAXIMUM_UPLOAD_SIZE_EXCEEDED") });
      return;
    }
    updateIncomeById(id, { taxProofError: null, taxProof: file });
    (async () => {
      try {
        const response = await Digit.UploadServices.Filestorage("profile", file, stateId);
        if (response?.data?.files?.length > 0) {
          updateIncomeById(id, { uploadedTaxProof: response.data.files[0].fileStoreId });
        } else {
          updateIncomeById(id, { taxProofError: t("CS_FILE_UPLOAD_ERROR") });
        }
      } catch {
        updateIncomeById(id, { taxProofError: t("CS_FILE_UPLOAD_ERROR") });
      }
    })();
  };

  const isIncomeComplete = (inc) => {
    if (inc.hasTaxId === null) return false;
    const taxSectionSatisfied =
      inc.hasTaxId === "No"
        ? true
        : (() => {
            const taxIdSatisfied = !inc.taxIdType || inc.taxIdValidated || !!inc.uploadedTaxProof;
            const hasBlockingTaxError = !!inc.taxIdError && !inc.uploadedTaxProof;
            return (
              !hasBlockingTaxError &&
              (!inc.taxIdType || inc.taxIdNumber) &&
              taxIdSatisfied
            );
          })();

    return Boolean(
      hasValidAnnualIncome(inc.annualIncome) &&
      inc.incomeSource &&
      taxSectionSatisfied
    );
  };


  const isDisabled =
    hasIncomeSource === null
      ? true
      : hasIncomeSource === "No"
      ? false
      : incomeList.length === 0 || !incomeList.every(isIncomeComplete);

  const goNext = () => {
    if (isViewMode) {
      onSelect(config.key, saved, false);
      return;
    }
    if (hasIncomeSource === "No") {
      onSelect(config.key, { hasIncomeSource: "No", incomeList: [] }, false);
      return;
    }

    const firstInc = incomeList[0] || {};
    onSelect(
      config.key,
      {
        hasIncomeSource: "Yes",
        incomeList,
        incomeSource: firstInc.incomeSource,
        annualIncome: firstInc.annualIncome,
        hasTaxId: firstInc.hasTaxId,
        taxIdType: firstInc.hasTaxId === "No" ? null : firstInc.taxIdType,
        taxIdNumber: firstInc.hasTaxId === "No" ? "" : firstInc.taxIdNumber,
        taxIdValidated: firstInc.hasTaxId === "No" ? false : firstInc.taxIdValidated,
        uploadedTaxProof: firstInc.hasTaxId === "No" ? null : firstInc.uploadedTaxProof,
        incomeProofType: firstInc.incomeProofType,
        incomeProofFile: firstInc.incomeProofFile,
        uploadedIncomeFile: firstInc.incomeProofFile?.fileStoreId || null,
      },
      false
    );
  };

  const onSkip = () => onSelect();

  return (
    <React.Fragment>
      <FormStep
        config={{
          ...config,
          texts: {
            ...config?.texts,
            submitBarLabel: isViewMode ? "COMMON_NEXT" : config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT",
          },
        }}
        onSelect={goNext}
        onSkip={onSkip}
        t={t}
        isDisabled={isViewMode ? false : isDisabled}
      >
        <FormField label={t("PROFILE_HAS_INCOME_SOURCE")} required t={t} />
        <RadioButtons
          options={[
            { code: "Yes", i18nKey: "COMMON_YES" },
            { code: "No", i18nKey: "COMMON_NO" },
          ]}
          optionsKey="i18nKey"
          isDependent={true}
          selectedOption={hasIncomeSource ? { code: hasIncomeSource } : null}
          onSelect={(val) => !isViewMode && setHasIncomeSource(val.code)}
          disabled={isViewMode}
          name="hasIncomeSource"
          style={{ display: "flex", flexWrap: "wrap", alignItems: "center" }}
          innerStyles={{ display: "flex", alignItems: "center", marginRight: "24px" }}
        />

        {/* Income Cards — rendered only when hasIncomeSource === "Yes" */}
        {hasIncomeSource === "Yes" && (
          <div className="income-details-list-wrapper">
            {incomeList.map((inc, index) => {
              const isValidateBtnDisabled = !inc.taxIdNumber || !!inc.taxIdError;
              const showTaxProof = inc.validateStatus === "error";

              return (
                <div key={inc.id} className="income-details-card">
                  <div className="income-details-card-header">
                    <div className="income-details-card-title">
                      {inc.incomeSource?.name
                        ? `${inc.incomeSource.name} ${t("PROFILE_INCOME")}`
                        : `${t("PROFILE_INCOME")} ${index + 1}`}
                    </div>
                    {incomeList.length > 1 && !isViewMode && (
                      <button
                        type="button"
                        onClick={() => handleRemoveIncome(inc.id)}
                        className="income-details-delete-btn"
                        title={t("REMOVE")}
                      >
                        <DeleteIcon fill="#a82227" style={{ width: "20px", height: "20px" }} />
                      </button>
                    )}
                  </div>

                  <div className="profile-grid-3col">
                    <FormField label={t("PROFILE_INCOME_SOURCE")} required t={t}>
                      <Dropdown
                        selected={inc.incomeSource}
                        select={(val) => updateIncomeById(inc.id, { incomeSource: val })}
                        option={INCOME_SOURCE_OPTIONS}
                        optionKey="name"
                        t={t}
                        style={fullWidth}
                        placeholder={t("PROFILE_SELECT_INCOME_SOURCE")}
                        disable={isViewMode}
                        optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
                      />
                    </FormField>

                    <FormField
                      label={t("PROFILE_ANNUAL_INCOME")}
                      required
                      error={
                        inc.annualIncome !== "" &&
                        (!Number.isFinite(Number(inc.annualIncome)) ||
                          Number(inc.annualIncome) <= 0)
                          ? t("PROFILE_ANNUAL_INCOME_ERROR")
                          : null
                      }
                      t={t}
                    >
                      <TextInput
                        t={t}
                        type="number"
                        name={`annualIncome_${inc.id}`}
                        value={inc.annualIncome}
                        onChange={(e) => {
                          const value = e.target.value;
                          if (Number(value) < 0) return;
                          updateIncomeById(inc.id, { annualIncome: value });
                        }}
                        placeholder="0"
                        style={fullWidth}
                        disable={isViewMode}
                      />
                    </FormField>

                    <FormField label={t("PROFILE_HAS_TAX_ID")} required t={t}>
                      <RadioButtons
                        options={[
                          { code: "Yes", i18nKey: "COMMON_YES" },
                          { code: "No", i18nKey: "COMMON_NO" },
                        ]}
                        optionsKey="i18nKey"
                        isDependent={true}
                        selectedOption={inc.hasTaxId ? { code: inc.hasTaxId } : null}
                        onSelect={(val) => {
                          if (isViewMode) return;
                          updateIncomeById(inc.id, {
                            hasTaxId: val.code,
                            taxIdType: null,
                            taxIdNumber: "",
                            taxIdError: null,
                            taxIdValidated: false,
                            validateStatus: null,
                            taxProof: null,
                            uploadedTaxProof: null,
                            taxProofError: null,
                          });
                        }}
                        disabled={isViewMode}
                        name={`hasTaxId_${inc.id}`}
                        style={{ display: "flex", flexWrap: "wrap", alignItems: "center", margin: "15px" }}
                        innerStyles={{ display: "flex", alignItems: "center", marginRight: "24px" }}
                      />
                    </FormField>

                  {inc.hasTaxId === "Yes" && (
                    <FormField label={t("PROFILE_TAX_ID_TYPE")} required t={t}>
                      <Dropdown
                        selected={inc.taxIdType}
                        select={(val) => handleTaxIdTypeChange(inc.id, val)}
                        option={TAX_ID_OPTIONS}
                        optionKey="i18nKey"
                        t={t}
                        style={fullWidth}
                        placeholder={t("PROFILE_SELECT_TAX_ID_TYPE")}
                        disable={isViewMode}
                        optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
                      />
                    </FormField>
                  )}


                    {inc.taxIdType && (
                      <FormField label={t(inc.taxIdType.i18nKey)} required error={inc.taxIdError} t={t}>
                        <div className="income-details-tax-row">
                          <div className="income-details-tax-wrap">
                            <TextInput
                              t={t}
                              type="text"
                              name={`taxIdNumber_${inc.id}`}
                              value={inc.taxIdNumber}
                              onChange={(e) => handleTaxIdNumberChange(inc, e)}
                              placeholder={TAX_VALIDATORS[inc.taxIdType.code]?.placeholder}
                              maxLength={TAX_VALIDATORS[inc.taxIdType.code]?.maxLength}
                              style={fullWidth}
                              disable={isViewMode}
                            />
                          </div>
                          <button
                            type="button"
                            onClick={() => handleValidateTaxId(inc)}
                            disabled={isViewMode || isValidateBtnDisabled}
                            className={`income-details-validate-btn ${inc.taxIdValidated ? "income-details-validate-btn-success" : ""} ${
                              isViewMode || isValidateBtnDisabled ? "income-details-validate-btn-disabled" : ""
                            }`}
                          >
                            {inc.taxIdValidated ? `✓ ${t("PROFILE_VALIDATED")}` : t("PROFILE_VALIDATE")}
                          </button>
                        </div>
                        {inc.validateStatus === "success" && (
                          <p className="income-details-validate-success-msg">{t("PROFILE_TAX_ID_VALID")}</p>
                        )}
                      </FormField>
                    )}

                    {showTaxProof && (
                      <FormField label={t("PROFILE_TAX_PROOF")} required t={t} error={inc.taxProofError}>
                        <UploadFile
                          onUpload={(e) => handleTaxProofSelect(inc.id, e)}
                          onDelete={
                            isViewMode
                              ? undefined
                              : () =>
                                  updateIncomeById(inc.id, {
                                    taxProof: null,
                                    uploadedTaxProof: null,
                                    taxProofError: null,
                                  })
                          }
                          message={inc.taxProof ? inc.taxProof.name : t("PROFILE_NO_FILE_SELECTED")}
                          accept=".pdf,.jpg,.jpeg,.png"
                          iserror={inc.taxProofError}
                          disabled={isViewMode}
                        />
                        <p className="document-upload-file-restriction">{t("CS_FILE_SIZE_RESTRICTIONS")}</p>
                      </FormField>
                    )}

                    <DocumentUploadCard
                      label={t("PROFILE_INCOME_PROOF")}
                      // required
                      options={INCOME_PROOF_OPTIONS}
                      selectedType={inc.incomeProofType}
                      onSelectType={(v) => updateIncomeById(inc.id, { incomeProofType: v })}
                      typePlaceholder={t("PROFILE_SELECT_PROOF_TYPE")}
                      file={inc.incomeProofFile}
                      onFileChange={(f) => updateIncomeById(inc.id, { incomeProofFile: f })}
                      t={t}
                      stateId={stateId}
                      disabled={isViewMode}
                    />
                  </div>
                </div>
              );
            })}

            {/* Add More Income Button */}
            {!isViewMode && (
              <div className="income-details-add-wrapper">
                <button
                  type="button"
                  onClick={handleAddIncome}
                  className="income-details-validate-btn"
                >
                  <span>{t("PROFILE_ADD_MORE_INCOME")}</span>
                </button>
              </div>
            )}
          </div>
        )}
      </FormStep>
    </React.Fragment>
  );
};

export default IncomeDetails;