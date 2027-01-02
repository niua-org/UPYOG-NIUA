import CHBSectionForm from "../components/CHBSectionForm";
import React, { useEffect, useState } from "react";
import { CardLabel, TextInput,Dropdown, TextArea } from "@nudmcdgnpm/digit-ui-react-components";
import { useLocation } from "react-router-dom";
import { Controller, useForm } from "react-hook-form";


/**
 * Renders the event fields in the Booking Details accordion.
 * @param {Object} props Section form props.
 * @param {function(string): string} props.t Translates field labels.
 * @param {Object} props.config Section configuration containing the draft key.
 * @param {Function} props.onSelect Sends submitted section values to the booking wizard.
 * @param {string} [props.userType] Selects the role-specific submission format.
 * @param {Object} props.formData Saved booking draft used to prefill the section.
 * @param {Object} [props.value] Selected venue and reused booking data. Defaults to formData.slotlist.
 * @returns {React.ReactElement} The embedded section form.
 */
const CHBSlotDetails
  = ({ t, config, onSelect, userType, formData,value=formData.slotlist}) => {
    const { pathname: url } = useLocation();
    let index = window.location.href.charAt(window.location.href.length - 1);
    const [specialCategory, setspecialcategory] = useState((formData.slots && formData.slots[index] && formData.slots[index].specialCategory) || formData?.slots?.specialCategory || value?.existingDataSet?.slots?.specialCategory || "");
    const [purpose, setpurpose] = useState((formData.slots && formData.slots[index] && formData.slots[index].purpose) || formData?.slots?.purpose || value?.existingDataSet?.slots?.purpose || "");

    const [purposeDescription, setPurposeDescription] = useState((formData.slots && formData.slots[index] && formData.slots[index].purposeDescription) || formData?.slots?.purposeDescription || value?.existingDataSet?.slots?.purposeDescription  || "");

    let validation = {};
    const tenantId =  Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
    const stateId = Digit.ULBService.getStateId();

    const { data: Category } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{ name: "SpecialCategory" }],
      {
        select: (data) => {
          const formattedData = data?.["CHB"]?.["SpecialCategory"]
          return formattedData;
        },
      });

    const { data: Purposes } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{ name: "Purpose" }],
      {
        select: (data) => {
          const formattedData = data?.["CHB"]?.["Purpose"]
          return formattedData;
        },
      });
    
    let category=[];
    let purposes=[];
  

      Category &&
      Category.map((chbDetails) => {
        category.push({ i18nKey: `CHB_${chbDetails.code}`, code: `${chbDetails.code}`, value: `${chbDetails.name}` });
      });

      Purposes &&
      Purposes.map((chbDetails) => {
        purposes.push({ i18nKey: `CHB_${chbDetails.code}`, code: `${chbDetails.code}`, value: `${chbDetails.name}` });
      });

    const { control } = useForm();
    function setpurposeDescription(e) {
      const input = e.target.value.replace(/[^a-zA-Z\s]/g, '');
      setPurposeDescription(input);
    }
    const goNext = () => {

      let owner = formData.slots && formData.slots[index];
      let ownerStep;
      if (userType === "citizen") {
        ownerStep = { ...owner,specialCategory,purpose,purposeDescription};
        onSelect(config.key, { ...formData[config.key], ...ownerStep }, false, index);
      } else {

        ownerStep = { ...owner,specialCategory,purpose,purposeDescription};
        onSelect(config.key, ownerStep, false, index);
      }

    };



    useEffect(() => {
      if (userType === "citizen") {
        goNext();
      }
    }, [specialCategory,purpose,purposeDescription]);


    return (
      <React.Fragment>
        <CHBSectionForm embedded
          config={config}
          onSelect={goNext}
          t={t}
          isDisabled={!specialCategory || !purpose || !purposeDescription}
        >
          <div className="chb-detail-fields">

        <div>
            {/* The category dropdown starts the two-column event row. */}
            <CardLabel>{`${t("CHB_SPECIAL_CATEGORY")}`} <span className="check-page-link-button">*</span></CardLabel>
            <Controller
              control={control}
              name={"specialCategory"}
              defaultValue={specialCategory}
              rules={{ required: t("CORE_COMMON_REQUIRED_ERRMSG") }}
              render={({ field }) => (
                <Dropdown
                  className="form-field chb-wizard-dropdown"
                  selected={specialCategory}
                  select={setspecialcategory}
                  option={category}
                  placeholder={"Select Special Category"}
                  optionKey="i18nKey"
                  t={t}
                />
              )}

            />
        </div>

        <div>
            {/* The purpose dropdown sits beside the category. */}
            <CardLabel>{`${t("CHB_PURPOSE")}`} <span className="check-page-link-button">*</span></CardLabel>
            <Controller
              control={control}
              name={"purpose"}
              defaultValue={purpose}
              rules={{ required: t("CORE_COMMON_REQUIRED_ERRMSG") }}
              render={({ field }) => (
                <Dropdown
                  className="form-field chb-wizard-dropdown"
                  selected={purpose}
                  placeholder={"Select Purpose"}
                  select={setpurpose}
                  option={purposes}
                  optionKey="i18nKey"
                  t={t}
                />
              )}
                />
        </div>

        <div className="chb-flow-wide">
          {/* The description uses the full row for longer text. */}
          <CardLabel>{`${t("CHB_PURPOSE_DESCRIPTION")}`} <span className="check-page-link-button">*</span></CardLabel>
          <TextArea
            t={t}
            type={"textarea"}
            isMandatory={false}
            optionKey="i18nKey"
            name="purposeDescription"
            placeholder={"Enter Purpose Description"}
            value={purposeDescription}
            onChange={setpurposeDescription}
            className="chb-chbaddress-details-wrapper"
            ValidationRequired={false}
            {...(validation = {
              isRequired: true,
              pattern: "^[a-zA-Z ]+$",
              type: "textarea",
              title: t("PURPOSE_DESCRIPTION_ERROR_MESSAGE"),
            })}
          />
        </div>
      </div>
        </CHBSectionForm>
      </React.Fragment>
    );
  };

export default CHBSlotDetails;