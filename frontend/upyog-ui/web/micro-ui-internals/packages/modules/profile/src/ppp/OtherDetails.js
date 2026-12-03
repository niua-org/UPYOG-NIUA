import React, { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { Dropdown, FormStep } from "@nudmcdgnpm/digit-ui-react-components";
import { FormField } from "../utils";

const YES_NO_OPTIONS = [
  { code: "YES", name: "Yes" },
  { code: "NO", name: "No" },
];

const DISTRICT_OPTIONS = ["District 1", "District 2", "District 3"].map((name) => ({ code: name, name }));
const BLOCK_OPTIONS = ["Block/Town 1", "Block/Town 2", "Block/Town 3"].map((name) => ({ code: name, name }));
const VILLAGE_OPTIONS = ["Village 1", "Village 2", "Village 3"].map((name) => ({ code: name, name }));
const LAND_UNIT_OPTIONS = ["Acre", "Bigha", "Biswa", "According to the states"].map((name) => ({
  code: name.toUpperCase().replace(/ /g, "_"),
  name,
}));

const OtherDetails = ({ t, config, onSelect, formData }) => {
  const [searchParams] = useSearchParams();
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const saved = formData?.[config?.key] || {};
  const [form, setForm] = useState({
    ownsAgriculturalLand: saved.ownsAgriculturalLand || null,
    landLocatedInState: saved.landLocatedInState || null,
    district: saved.district || null,
    blockTown: saved.blockTown || null,
    wardVillage: saved.wardVillage || null,
    landUnit: saved.landUnit || null,
  });
  const [errors, setErrors] = useState({});

  const updateField = (field, value) => {
    setForm((previous) => ({ ...previous, [field]: value }));
    setErrors((previous) => ({ ...previous, [field]: null }));
  };

  const showAgriculturalDetails = form.ownsAgriculturalLand?.code === "YES";
  const showLandLocation = showAgriculturalDetails && !!form.landLocatedInState;

  const validate = () => {
    const nextErrors = {};
    if (!form.ownsAgriculturalLand) nextErrors.ownsAgriculturalLand = "CORE_COMMON_REQUIRED_ERRMSG";
    if (showAgriculturalDetails) {
      if (!form.landLocatedInState) nextErrors.landLocatedInState = "CORE_COMMON_REQUIRED_ERRMSG";
      if (showLandLocation) {
        if (!form.district) nextErrors.district = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.blockTown) nextErrors.blockTown = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.wardVillage) nextErrors.wardVillage = "CORE_COMMON_REQUIRED_ERRMSG";
        if (!form.landUnit) nextErrors.landUnit = "CORE_COMMON_REQUIRED_ERRMSG";
      }
    }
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
          header: config?.texts?.header || "Other Details",
          submitBarLabel: isViewMode ? "COMMON_NEXT" : (config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT"),
        },
      }}
      onSelect={handleNext}
      isDisabled={isViewMode ? false : !form.ownsAgriculturalLand || (showAgriculturalDetails && (
        !form.landLocatedInState ||
        (showLandLocation && (!form.district || !form.blockTown || !form.wardVillage || !form.landUnit))
      ))}
      t={t}
    >
      <div className="rural-property-section">
        <div className="rural-property-section-title">
          {t("PROFILE_AGRICULTURE_PROPERTY_DETAILS", "Agriculture Property Details")}
        </div>
        <div className="profile-grid-3col">
          <FormField
            label={t("PROFILE_OWN_AGRICULTURAL_LAND", "Do you own agricultural land")}
            required
            error={errors.ownsAgriculturalLand}
            t={t}
          >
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
                    blockTown: null,
                    wardVillage: null,
                    landUnit: null,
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
            <FormField
              label={t("PROFILE_AGRICULTURAL_LAND_IN_STATE", "Is land located in State")}
              required
              error={errors.landLocatedInState}
              t={t}
            >
              <Dropdown
                selected={form.landLocatedInState}
                select={(value) => {
                  setForm((previous) => ({
                    ...previous,
                    landLocatedInState: value,
                    district: null,
                    blockTown: null,
                    wardVillage: null,
                    landUnit: null,
                  }));
                  setErrors((previous) => ({
                    ...previous,
                    landLocatedInState: null,
                    district: null,
                    blockTown: null,
                    wardVillage: null,
                    landUnit: null,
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
              <FormField label={t("PROFILE_DISTRICT", "District")} required error={errors.district} t={t}>
                <Dropdown
                  selected={form.district}
                  select={(value) => updateField("district", value)}
                  option={DISTRICT_OPTIONS}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              <FormField label={t("PROFILE_BLOCK_TOWN", "Block/Town")} required error={errors.blockTown} t={t}>
                <Dropdown
                  selected={form.blockTown}
                  select={(value) => updateField("blockTown", value)}
                  option={BLOCK_OPTIONS}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              <FormField label={t("PROFILE_WARD_VILLAGE", "Ward/Village")} required error={errors.wardVillage} t={t}>
                <Dropdown
                  selected={form.wardVillage}
                  select={(value) => updateField("wardVillage", value)}
                  option={VILLAGE_OPTIONS}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              <FormField label={t("PROFILE_UNIT_OF_LAND", "Unit of land")} required error={errors.landUnit} t={t}>
                <Dropdown
                  selected={form.landUnit}
                  select={(value) => updateField("landUnit", value)}
                  option={LAND_UNIT_OPTIONS}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
            </>
          )}
        </div>
      </div>

      <div className="rural-property-section">
        <div className="rural-property-section-title">
          {t("PROFILE_EDUCATION_DETAILS", "Education Details")}
        </div>
      </div>
    </FormStep>
  );
};

export default OtherDetails;
