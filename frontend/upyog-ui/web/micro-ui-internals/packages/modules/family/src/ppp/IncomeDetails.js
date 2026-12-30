import React, { useState, useEffect } from "react";
import { useSearchParams } from "react-router-dom";
import { FormStep, Dropdown, TextInput, UploadFile, RadioButtons, DeleteIcon, CardLabelError } from "@nudmcdgnpm/digit-ui-react-components";
import { TAX_VALIDATORS, FormField, formatMasterOptions } from "../utils";
import DocumentUploadCard from "../utils/DocumentUploadCard";
import MandatoryFieldsNote from "../utils/MandatoryFieldsNote";

/**
 * IncomeDetails — Multi-Income Step Component for Create Family / Join Family flow.
 *
 * Features:
 * - Radio selection for "Do you have an income source?" (Yes / No).
 * - Supports adding multiple income entries without a configured entry limit.
 * - "+ Add More Income" button below the income cards.
 * - Individual Delete button for income cards (Income 1 cannot be removed if Yes).
 * - Independent Occupation, Annual Income, Tax ID validation/proof, and Income Proof upload per card.
 * - Keyed by stable `inc.id` (not index) to prevent async upload race conditions.
 * - Displays a remaining mandatory-field count beside Save & Next.
 */

const hasValidAnnualIncome = (value) => {
  const amount = Number(value);
  return value !== "" && Number.isFinite(amount) && amount > 0;
};

const formatDateForTaxVerification = (value) => {
  if (!value) return "";
  if (typeof value === "number") {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? "" : date.toISOString().slice(0, 10);
  }
  if (/^\d{2}\/\d{2}\/\d{4}$/.test(value)) {
    const [day, month, year] = value.split("/");
    return `${year}-${month}-${day}`;
  }
  if (/^\d{2}-\d{2}-\d{4}$/.test(value)) {
    const [day, month, year] = value.split("-");
    return `${year}-${month}-${day}`;
  }
  return /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : "";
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
  verificationSource: null,
  validateStatus: null,
  taxProof: null,
  uploadedTaxProof: null,
  taxProofError: null,
  incomeProofType: null,
  incomeProofFile: null,
});

const IncomeDetails = ({ t, config, onSelect, formData }) => {
  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const stateId = Digit.ULBService.getStateId();
  const tenantId = Digit.ULBService.getCurrentTenantId() || stateId;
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
          verificationSource: saved.verificationSource || null,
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


  // MDMS: Tax ID Types Income Proof Types & Income Source
  const { data: incomeMdms = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [{ name: "TaxIdTypes" }, { name: "IncomeProof" }, {name: "IncomeSource"}],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          taxIdTypes: formatMasterOptions(family.TaxIdTypes),
          incomeProof: formatMasterOptions(family.IncomeProof),
          incomeSources: formatMasterOptions(family.IncomeSource),
        };
      },
    }
  );
  const { taxIdTypes: TAX_ID_OPTIONS = [], incomeProof: INCOME_PROOF_OPTIONS = [], incomeSources: INCOME_SOURCE_OPTIONS=[] } = incomeMdms;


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

  // Append another income entry to the form.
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
      verificationSource: null,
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
      verificationSource: null,
      validateStatus: null,
      taxIdError: val && !isValid ? t("PROFILE_INVALID_TAX_ID") : null,
    });
  };

  const handleValidateTaxId = async (inc) => {
    if (!inc.taxIdNumber || !inc.taxIdType) return;
    const isValid = TAX_VALIDATORS[inc.taxIdType.code]?.pattern.test(inc.taxIdNumber);
    if (!isValid) {
      updateIncomeById(inc.id, {
        taxIdValidated: false,
        validateStatus: "error",
        taxIdError: t("PROFILE_INVALID_TAX_ID"),
      });
      return;
    }

    const requestData = { tenantId };
    if (inc.taxIdType.code === "PAN") {
      const profile = formData?.profileDetails || {};
      const fullName = [profile.firstName, profile.lastName].filter(Boolean).join(" ") || profile.name || "";
      const dob = formatDateForTaxVerification(profile.dob);
      if (!String(fullName).trim() || !dob) {
        updateIncomeById(inc.id, {
          taxIdValidated: false,
          validateStatus: "error",
          taxIdError: t("PROFILE_FIELD_REQUIRED"),
        });
        return;
      }
      requestData.pan = inc.taxIdNumber;
      requestData.fullName = String(fullName).trim();
      requestData.dob = dob;
      if (profile.gender?.code || profile.gender?.value || profile.gender) {
        requestData.gender = profile.gender?.code || profile.gender?.value || profile.gender;
      }
    } else if (inc.taxIdType.code === "TAN") {
      requestData.tan = inc.taxIdNumber;
    } else if (inc.taxIdType.code === "GST") {
      requestData.gstin = inc.taxIdNumber;
    } else {
      return;
    }

    updateIncomeById(inc.id, { taxIdValidating: true, taxIdError: null });
    try {
      const response =
        inc.taxIdType.code === "PAN"
          ? await Digit.TaxVerificationService.verifyPan(requestData)
          : inc.taxIdType.code === "TAN"
            ? await Digit.TaxVerificationService.verifyTan(requestData)
            : await Digit.TaxVerificationService.searchGst(requestData);

      if (response?.isVerified === true) {
        updateIncomeById(inc.id, {
          taxIdValidated: true,
          taxIdValidating: false,
          verificationSource: response.source || null,
          validateStatus: "success",
          taxIdError: null,
          taxProof: null,
          uploadedTaxProof: null,
          taxProofError: null,
        });
      } else {
        updateIncomeById(inc.id, {
          taxIdValidated: false,
          taxIdValidating: false,
          verificationSource: null,
          validateStatus: "error",
          taxIdError:
            response?.errorDetails?.errorMessage ||
            response?.message ||
            t("PROFILE_INVALID_TAX_ID"),
        });
      }
    } catch (error) {
      console.error("Tax ID verification error:", error);
      updateIncomeById(inc.id, {
        taxIdValidated: false,
        taxIdValidating: false,
        verificationSource: null,
        validateStatus: "error",
        taxIdError:
          error?.response?.data?.errorDetails?.errorMessage ||
          error?.response?.data?.message ||
          error?.response?.data?.Errors?.[0]?.message ||
          error?.response?.data?.Errors?.[0]?.description ||
          t("CORE_COMMON_ERROR"),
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
  const mandatoryFieldsRemaining = hasIncomeSource === null
    ? 1
    : hasIncomeSource === "No"
      ? 0
      : incomeList.reduce((count, inc) => {
          let missing = 0;
          if (!inc.incomeSource) missing += 1;
          if (!hasValidAnnualIncome(inc.annualIncome)) missing += 1;
          if (inc.hasTaxId === null) missing += 1;
          if (inc.hasTaxId === "Yes" && inc.taxIdType) {
            if (!inc.taxIdNumber) missing += 1;
            if (!inc.taxIdValidated && !inc.uploadedTaxProof) missing += 1;
          }
          return count + missing;
        }, 0);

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
        submitBarNote={<MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />}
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
              const isValidateBtnDisabled = !inc.taxIdNumber || !!inc.taxIdError || inc.taxIdValidating;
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
                        <DeleteIcon fill="#a82227" />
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
                        className="income-details-field-full-width"
                        placeholder={t("PROFILE_SELECT_INCOME_SOURCE")}
                        disable={isViewMode}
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
                        className="income-details-field-full-width"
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
                        disabled={isViewMode || inc.taxIdValidating}
                        name={`hasTaxId_${inc.id}`}
                        additionalWrapperClass="income-details-radio income-details-radio-tax-id"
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
                        className="income-details-field-full-width"
                        placeholder={t("PROFILE_SELECT_TAX_ID_TYPE")}
                        disable={isViewMode || inc.taxIdValidating}
                      />
                    </FormField>
                  )}


                    {inc.taxIdType && (
                      <FormField label={t(inc.taxIdType.i18nKey)} required t={t}>
                        <div className="income-details-tax-row">
                          <div className="income-details-tax-wrap">
                            <div className="profile-api-validation-input-wrap">
                              <TextInput
                                t={t}
                                type="text"
                                name={`taxIdNumber_${inc.id}`}
                                value={inc.taxIdNumber}
                                onChange={(e) => handleTaxIdNumberChange(inc, e)}
                                placeholder={TAX_VALIDATORS[inc.taxIdType.code]?.placeholder}
                                maxLength={TAX_VALIDATORS[inc.taxIdType.code]?.maxLength}
                                className="income-details-field-full-width profile-api-validation-field"
                                disable={isViewMode || inc.taxIdValidating}
                              />
                              {(inc.validateStatus === "success" || inc.validateStatus === "error") && (
                                <span
                                  className={`profile-api-validation-icon profile-api-validation-icon-${
                                    inc.validateStatus === "success" ? "valid" : "invalid"
                                  }`}
                                  role="status"
                                  aria-label={
                                    inc.validateStatus === "success"
                                      ? t("PROFILE_VALIDATED")
                                      : t(inc.taxIdError)
                                  }
                                  title={inc.validateStatus === "error" ? t(inc.taxIdError) : t("PROFILE_VALIDATED")}
                                >
                                  {inc.validateStatus === "success" ? "✓" : "✕"}
                                </span>
                              )}
                            </div>
                            {inc.taxIdError && (
                              <CardLabelError className="profile-api-validation-error">
                                {t(inc.taxIdError)}
                              </CardLabelError>
                            )}
                          </div>
                          <button
                            type="button"
                            onClick={() => handleValidateTaxId(inc)}
                            disabled={isViewMode || isValidateBtnDisabled}
                            className={`income-details-validate-btn ${inc.taxIdValidated ? "income-details-validate-btn-success" : ""} ${
                              isViewMode || isValidateBtnDisabled ? "income-details-validate-btn-disabled" : ""
                            }`}
                          >
                            {inc.taxIdValidating
                              ? t("COMMON_VALIDATING")
                              : inc.taxIdValidated
                                ? `✓ ${t("PROFILE_VALIDATED")}`
                                : t("PROFILE_VALIDATE")}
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
                        {!inc.uploadedTaxProof && <MandatoryFieldsNote t={t} showCount={false} />}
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