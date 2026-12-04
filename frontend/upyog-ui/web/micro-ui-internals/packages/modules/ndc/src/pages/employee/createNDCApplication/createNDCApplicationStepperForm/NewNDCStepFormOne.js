import React from "react";
import { useDispatch, useSelector } from "react-redux";
import { FormComposer, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { updateNDCForm } from "../../../../redux/actions/NDCFormActions";
import { useState } from "react";
import { Loader } from "../../../../components/Loader";
import { isBillChecked } from "../../../../utils";
import _ from "lodash";

/**
 * Step 1 component of the employee NDC creation wizard.
 *
 * Captures property selection, Water/Sewerage/Trade License due status checks, and
 * NDC reason via `FormComposer`, creates the initial NDC application when none exists yet,
 * and advances to the Document Upload step.
 *
 * @param {Object} props - Stepper step props.
 * @param {Object} props.config - Step configuration descriptor (`key`, `currStepConfig`, `texts`, `currStepNumber`).
 * @param {Function} props.onGoNext - Handler invoked to advance to Step 2.
 * @param {Function} props.onBackClick - Handler invoked when navigating back.
 * @param {Function} props.t - `i18next` translation function.
 * @returns {JSX.Element} Employee NDC Step 1 form.
 */
export const NewNDCStepFormOne = ({ config, onGoNext, onBackClick, t }) => {
  const dispatch = useDispatch();
  const [showToast, setShowToast] = useState(false);
  const [error, setError] = useState("");
  const [getLoader, setLoader] = useState(false);

  const currentStepData = useSelector((state) =>
    state.ndc.NDCForm.formData && state.ndc.NDCForm.formData[config.key] ? state.ndc.NDCForm.formData[config.key] : {}
  );

  const checkApiDataCheck = useSelector((state) => state.ndc.NDCForm?.formData?.apiData);

  const checkFormData = useSelector((state) => state.ndc.NDCForm.formData || {});

  const tenantId = window.localStorage.getItem("Employee.tenant-id");

  /**
   * Validates Step 1 fields and due checks, creates the NDC application if not yet saved,
   * and advances to Step 2.
   *
   * @param {Object} data - Latest form values submitted by `FormComposer`.
   * @returns {void}
   */
  function goNext(data) {
    const stepData = {
      ...currentStepData,
      ...data,
    };
    const missingFields = validateStepData(stepData);

    if (missingFields.length > 0) {
      setError(`${missingFields[0]}`);
      setShowToast(true);
      setTimeout(() => {
        setShowToast(false);
      }, 3000);
      return;
    }
    if (checkFormData?.apiData?.Applications?.[0]?.applicationNo || checkFormData?.responseData?.[0]?.applicationNo) {
      onGoNext();
      return;
    }
    createApplication(stepData);
    onGoNext();
  }

  /**
   * Submits a new NDC application draft (`INITIATE` action) for the selected property and services.
   *
   * @param {Object} data - Validated Step 1 form data.
   * @returns {Promise<{isSuccess: boolean, response: Object}|undefined>} Creation result payload.
   */
  const createApplication = async (data) => {
    setLoader(true);
    const applicant = Digit.UserService.getUser()?.info || {};
    const auditDetails = data?.cpt?.details?.auditDetails;
    const applicantId = applicant?.uuid;

    const owners = (data?.cpt?.details?.owners || [])?.map((owner) => {
      const newOwner = JSON.parse(JSON.stringify(owner));

      delete newOwner.status;

      if (newOwner?.name?.trim()?.toLowerCase() === data?.PropertyDetails?.firstName?.trim()?.toLowerCase()) {
        newOwner.emailId = data?.PropertyDetails?.email;
        newOwner.isPrimaryOwner = true;
      }

      return newOwner;
    });

    // Build owners array
    // const owners = [
    //   {
    //     name: data?.PropertyDetails?.firstName,
    //     mobileNumber: data?.PropertyDetails?.mobileNumber,
    //     gender: data?.PropertyDetails?.gender,
    //     emailId: data?.PropertyDetails?.email,
    //     type: "CITIZEN",
    //   },
    // ];

    // Prepare NdcDetails
    const ndcDetails = [];

    // Add each water connection to NdcDetails
    (data?.PropertyDetails?.waterConnection || []).forEach((wc) => {
      if (wc?.connectionNo && isBillChecked(wc)) {
        ndcDetails.push({
          uuid: wc?.billData?.id,
          applicantId: applicantId,
          businessService: "WS",
          consumerCode: wc?.connectionNo,
          additionalDetails: {
            propertyAddress: data?.PropertyDetails?.address,
            propertyType: data?.cpt?.details?.usageCategory,
            // connectionType: wc?.billData,
            // meterNumber: "NOT_AVAILABLE"
          },
          dueAmount: Number(wc?.billData?.totalAmount ?? 0),
          status: wc?.billData?.status,
        });
      }
    });

    // Add each sewerage connection to NdcDetails
    (data?.PropertyDetails?.sewerageConnection || []).forEach((sc) => {
      if (sc?.connectionNo && isBillChecked(sc)) {
        ndcDetails.push({
          uuid: sc?.billData?.id,
          applicantId: applicantId,
          businessService: "SW",
          consumerCode: sc?.connectionNo,
          additionalDetails: {
            propertyAddress: data?.PropertyDetails?.address,
            propertyType: data?.cpt?.details?.usageCategory,
          },
          dueAmount: Number(sc?.billData?.totalAmount ?? 0),
          status: sc?.billData?.status,
        });
      }
    });

    (data?.PropertyDetails?.tradeLicense || []).forEach((tl) => {
      if (tl?.connectionNo && isBillChecked(tl)) {
        ndcDetails.push({
          uuid: tl?.billData?.id,
          applicantId: applicantId,
          businessService: "TL",
          consumerCode: tl?.connectionNo,
          additionalDetails: {
            propertyAddress: data?.PropertyDetails?.address,
            propertyType: data?.cpt?.details?.usageCategory,
          },
          dueAmount: Number(tl?.billData?.totalAmount ?? 0),
          status: tl?.billData?.status,
        });
      }
    });

    if (data?.PropertyDetails?.propertyBillData?.billData) {
      const billData = data?.PropertyDetails?.propertyBillData?.billData;
      ndcDetails.push({
        uuid: billData?.id,
        applicantId: applicantId,
        businessService: "PT",
        consumerCode: data?.cpt?.id,
        additionalDetails: {
          propertyAddress: data?.PropertyDetails?.address,
          propertyType: data?.cpt?.details?.usageCategory,
          reason: data?.NDCReason?.reason,
          remarks: data?.PropertyDetails?.remarks,
        },
        dueAmount: billData?.totalAmount || 0,
        status: billData?.status,
      });
    }

    // Final payload
    const payload = {
      Applications: [
        {
          tenantId,
          owners,
          NdcDetails: ndcDetails,
          Documents: [],
          active: true,
          reason: data?.NDCReason?.code,
          workflow: {
            action: "INITIATE",
          },
        },
      ],
    };

    // const response = await Digit.NDCService.NDCcreate({ tenantId, details: payload });

    // if (response?.ResponseInfo?.status === "successful") {
    //   dispatch(updateNDCForm("apiData", response));
    //   onGoNext();
    //   return { isSuccess: true, response };
    // } else {
    //   return { isSuccess: false, response };
    // }
    try {
      const response = await Digit.NDCService.NDCcreate({ tenantId, details: payload });
      setLoader(false);
      if (response?.ResponseInfo?.status === "successful") {
        dispatch(updateNDCForm("apiData", response));
        onGoNext();
        return { isSuccess: true, response };
      } else {
        return { isSuccess: false, response };
      }
    } catch (error) {
      setLoader(false);
    }
  };

  /**
   * Validates Property Tax, Water, Sewerage, Trade License dues/checks, mandatory applicant
   * fields, and input formats before permitting progression to Step 2.
   *
   * @param {Object} data - Merged Step 1 form values.
   * @returns {Array<string>} List of localized validation error messages.
   */
  function validateStepData(data) {
    const missingFields = [];
    const invalidFields = [];

    const cpt = data?.cpt || {};
    const cptDetails = cpt?.details || {};
    const propertyDetails = data?.PropertyDetails || {};
    const NDCReason = data?.NDCReason || {};

    if (!data?.cpt?.dues) {
      invalidFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_PROPERTY_TAX")} ${cpt?.id}`);
    }
    if (data?.cpt?.dues?.totalAmount > 0) {
      invalidFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_PROPERTY_TAX")} ${cpt?.id}`);
    }

    if (propertyDetails?.waterConnection?.length > 0) {
      propertyDetails.waterConnection.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            invalidFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_WATER_CONNECTION")} ${value?.connectionNo}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            invalidFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_WATER_CONNECTION")} ${value?.connectionNo}`);
          }
        }
      });
    }

    if (propertyDetails?.sewerageConnection?.length > 0) {
      propertyDetails.sewerageConnection.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            invalidFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_SEWERAGE_CONNECTION")} ${value?.connectionNo}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            invalidFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_SEWERAGE_CONNECTION")} ${value?.connectionNo}`);
          }
        }
      });
    }

    if (propertyDetails?.tradeLicense?.length > 0) {
      propertyDetails.tradeLicense.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            const checkMsg =
              t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE") !== "NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE"
                ? t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE")
                : "Please check status of Trade License";
            invalidFields.push(`${checkMsg} ${value?.connectionNo}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            const payMsg =
              t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE") !== "NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE"
                ? t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE")
                : "Please pay dues of Trade License";
            invalidFields.push(`${payMsg} ${value?.connectionNo}`);
          }
        }
      });
    }

    // Mandatory Field Checks
    if (!cpt?.id) missingFields.push(t("NDC_MESSAGE_PROPERTY_ID"));
    if (!cptDetails || Object.keys(cptDetails).length === 0) missingFields.push(t("NDC_MESSAGE_PLEASE_SEARCH_PROPERTY_ID"));
    if (!propertyDetails?.firstName) missingFields.push(t("NDC_MESSAGE_FIRST_NAME"));
    // if (!propertyDetails?.lastName) missingFields.push(t("NDC_MESSAGE_LAST_NAME"));
    if (!propertyDetails?.mobileNumber) missingFields.push(t("NDC_MESSAGE_MOBILE_NUMBER"));
    if (!propertyDetails?.address) missingFields.push(t("NDC_MESSAGE_ADDRESS"));
    if (!propertyDetails?.email) missingFields.push(t("NDC_MESSAGE_EMAIL"));
    // if (propertyDetails?.waterConnection?.length === 0) missingFields.push(t("NDC_MESSAGE_WATER_CONNECTION"));
    // if (propertyDetails?.sewerageConnection?.length === 0) missingFields.push(t("NDC_MESSAGE_SEWERAGE_CONNECTION"));
    if (!NDCReason?.code) missingFields.push(t("NDC_MESSAGE_NDC_REASON"));

    // Format Validations
    const nameRegex = /^[A-Za-z\s]+$/;
    // const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    const emailRegex = /^(?!\.)(?!.*\.\.)[a-zA-Z0-9._%+-]+@[a-zA-Z0-9-]+(\.[a-zA-Z]{2,})+$/;

    const mobileRegex = /^[6-9]\d{9}$/;

    if (propertyDetails?.firstName && !nameRegex.test(propertyDetails.firstName)) {
      invalidFields.push(t("NDC_MESSAGE_FIRST_NAME_ONLY_ALPHABETS_ALLOWED"));
    }

    // if (propertyDetails?.lastName) {
    //   if (!nameRegex.test(propertyDetails.lastName)) {
    //     invalidFields.push(t("NDC_MESSAGE_LAST_NAME_ONLY_ALPHABETS_ALLOWED"));
    //   } else if (propertyDetails.lastName.length > 100) {
    //     invalidFields.push(t("NDC_MESSAGE_LAST_NAME_MAX_100_CHARACTERS"));
    //   }
    // }

    if (propertyDetails?.email && !emailRegex.test(propertyDetails.email)) {
      invalidFields.push(t("NDC_MESSAGE_EMAIL_INVALID_FORMAT"));
    }

    if (propertyDetails?.mobileNumber && !mobileRegex.test(propertyDetails.mobileNumber)) {
      invalidFields.push(t("NDC_MESSAGE_MOBILE_NUMBER_MUST_BE_A_VALID_TEN_DIGIT_INDIAN_NUMBER"));
    }

    const allErrors = [...missingFields, ...invalidFields];
    return allErrors;
  }

  /**
   * Navigates back to the previous wizard step.
   *
   * @param {Object} data - Current Step 1 form data.
   * @returns {void}
   */
  function onGoBack(data) {
    onBackClick(config.key, data);
  }

  /**
   * Persists Step 1 field changes into Redux when form values differ from the stored slice.
   *
   * @param {boolean} [setValue=true] - Flag emitted by `FormComposer`.
   * @param {Object} data - Current Step 1 form values.
   * @returns {void}
   */
  const onFormValueChange = (setValue = true, data) => {
    if (!_.isEqual(data, currentStepData)) {
      dispatch(updateNDCForm(config.key, data));
    }
  };

  /**
   * Dismisses the validation error toast banner.
   *
   * @returns {void}
   */
  const closeToast = () => {
    setShowToast(false);
    setError("");
  };

  return (
    <React.Fragment>
      <FormComposer
        defaultValues={currentStepData}
        config={config.currStepConfig}
        onSubmit={goNext}
        onFormValueChange={onFormValueChange}
        label={t(`${config?.texts?.submitBarLabel}`)}
        currentStep={config.currStepNumber}
        onBackClick={onGoBack}
      />
      {getLoader && <Loader page={true} />}
      {showToast && <Toast isDleteBtn={true} error={true} label={error} onClose={closeToast} />}
    </React.Fragment>
  );
};
