import "../../../../css/ndc.css";
import React from "react";
import { useDispatch, useSelector } from "react-redux";
import { FormComposer, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { updateNDCForm } from "../../../redux/actions/NDCFormActions";
import { useState } from "react";
import { Loader } from "../../../components/Loader";
import { isBillChecked } from "../../../utils";
import _ from "lodash";

/**
 * Step 1 component of the citizen NDC creation/edit wizard.
 *
 * Renders the Property Search, Property Details (Water, Sewerage, Trade License due checks),
 * and NDC Reason form sections via `FormComposer`, validates zero-due prerequisites before
 * proceeding, and creates or updates the draft NDC application before advancing to Step 2.
 *
 * @param {Object} props - Stepper step props.
 * @param {Object} props.config - Step configuration descriptor (`key`, `currStepConfig`, `texts`).
 * @param {Function} props.onGoNext - Handler invoked after draft creation/update succeeds.
 * @param {Function} props.onBackClick - Handler invoked when navigating back.
 * @param {Function} props.t - `i18next` translation function.
 * @returns {JSX.Element} Citizen NDC Step 1 form.
 */
export const NewNDCStepFormOne = ({ config, onGoNext, onBackClick, t }) => {
  const dispatch = useDispatch();

  const [showToast, setShowToast] = useState(false);
  const [error, setError] = useState("");
  const [getLoader, setLoader] = useState(false);

  const id = window.location.pathname.match(/(NDC-[A-Za-z0-9\-_]+)/)?.[1] || window.location.pathname.split("/").pop();

  /*
   * =========================================================
   * CURRENT STEP DATA
   * =========================================================
   */

  const currentStepData = useSelector((state) =>
    state.ndc.NDCForm.formData && state.ndc.NDCForm.formData[config.key] ? state.ndc.NDCForm.formData[config.key] : {},
  );

  /*
   * =========================================================
   * API DATA
   * =========================================================
   */

  const checkApiDataCheck = useSelector((state) => state.ndc.NDCForm?.formData?.apiData);

  const checkFormData = useSelector((state) => state.ndc.NDCForm.formData || {});

  /*
   * =========================================================
   * TENANT
   * =========================================================
   */

  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  /*
   * =========================================================
   * GO NEXT
   * =========================================================
   *
   * IMPORTANT:
   * Validate the latest data received from FormComposer.
   *
   * We merge it with currentStepData because some components
   * may update only part of the step data.
   */

  /**
   * Validates Step 1 fields and due checks, then creates or updates the draft NDC application.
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
      setError(missingFields[0]);
      setShowToast(true);

      setTimeout(() => {
        setShowToast(false);
      }, 3000);

      return;
    }

    const isRealId = id && id.startsWith("NDC-");

    if (checkFormData?.apiData?.Applications?.[0]?.applicationNo || checkFormData?.responseData?.[0]?.applicationNo || isRealId) {
      updateApplication(stepData);
    } else {
      createApplication(stepData);
    }
  }

  /*
   * =========================================================
   * CREATE APPLICATION
   * =========================================================
   */

  /**
   * Creates a new NDC application draft (`INITIATE` action) and advances to Step 2 on success.
   *
   * @param {Object} data - Validated Step 1 form data.
   * @returns {Promise<{isSuccess: boolean, response: Object}|undefined>} Creation result payload.
   */
  const createApplication = async (data) => {
    const applicant = Digit.UserService.getUser()?.info || {};

    const applicantId = applicant?.uuid;

    /*
     * =======================================================
     * OWNERS
     * =======================================================
     */

    const owners = (data?.cpt?.details?.owners || []).map((owner) => {
      const newOwner = JSON.parse(JSON.stringify(owner));

      delete newOwner.status;

      if (newOwner?.name?.trim()?.toLowerCase() === data?.PropertyDetails?.firstName?.trim()?.toLowerCase()) {
        newOwner.emailId = data?.PropertyDetails?.email;

        newOwner.isPrimaryOwner = true;
      }

      return newOwner;
    });

    /*
     * =======================================================
     * NDC DETAILS
     * =======================================================
     */

    const ndcDetails = [];

    /*
     * =======================================================
     * WATER CONNECTION
     * =======================================================
     */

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
          },

          dueAmount: Number(wc?.billData?.totalAmount ?? 0),

          status: wc?.billData?.status,
        });
      }
    });

    /*
     * =======================================================
     * SEWERAGE CONNECTION
     * =======================================================
     */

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

    /*
     * =======================================================
     * TRADE LICENSE
     * =======================================================
     */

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

    /*
     * =======================================================
     * PROPERTY TAX
     * =======================================================
     */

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

    /*
     * =======================================================
     * FINAL CREATE PAYLOAD
     * =======================================================
     */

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

    try {
      const response = await Digit.NDCService.NDCcreate({
        tenantId,
        details: payload,
      });

      setLoader(false);

      if (response?.ResponseInfo?.status === "successful") {
        dispatch(updateNDCForm("apiData", response));

        onGoNext();

        return {
          isSuccess: true,
          response,
        };
      }

      return {
        isSuccess: false,
        response,
      };
    } catch (error) {
      setLoader(false);

      console.error("NDC create application error:", error);

      return {
        isSuccess: false,
        error,
      };
    }
  };

  /*
   * =========================================================
   * UPDATE APPLICATION
   * =========================================================
   */

  /**
   * Updates an existing citizen NDC draft application (`INITIATE` action) with edited Step 1
   * property/service details and advances to Step 2 on success.
   *
   * @param {Object} data - Validated Step 1 form data.
   * @returns {Promise<{isSuccess: boolean, response: Object}|undefined>} Update result payload.
   */
  const updateApplication = async (data) => {
    const applicant = Digit.UserService.getUser()?.info || {};

    const applicantId = applicant?.uuid;

    /*
     * =======================================================
     * OWNERS
     * =======================================================
     */

    const owners = checkApiDataCheck?.Applications?.[0]?.owners || checkFormData?.responseData?.[0]?.owners;

    /*
     * =======================================================
     * NDC DETAILS
     * =======================================================
     */

    let ndcDetails = [];

    /*
     * If NDC details already exist in API response,
     * preserve them.
     */

    if (checkFormData?.responseData?.[0]?.NdcDetails?.length > 0) {
      ndcDetails = checkFormData.responseData[0].NdcDetails;
    } else {
      /*
       * =====================================================
       * WATER CONNECTION
       * =====================================================
       */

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
            },

            dueAmount: Number(wc?.billData?.totalAmount ?? 0),

            status: wc?.billData?.status,
          });
        }
      });

      /*
       * =====================================================
       * SEWERAGE CONNECTION
       * =====================================================
       */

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

      /*
       * =====================================================
       * TRADE LICENSE
       * =====================================================
       */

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

      /*
       * =====================================================
       * PROPERTY TAX
       * =====================================================
       */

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
    }

    /*
     * =======================================================
     * APPLICATION NUMBER / UUID
     * =======================================================
     */

    const existingApplication = checkApiDataCheck?.Applications?.[0];

    const appNumber = existingApplication?.applicationNo;

    const apUUid = existingApplication?.uuid;

    /*
     * =======================================================
     * FINAL UPDATE PAYLOAD
     * =======================================================
     */

    const payload = {
      Applications: [
        {
          tenantId,

          owners,

          NdcDetails: ndcDetails,

          Documents: existingApplication?.Documents || [],

          active: true,

          reason: data?.NDCReason?.code,

          auditDetails: existingApplication?.auditDetails || data?.cpt?.details?.auditDetails,

          applicationNo: appNumber,

          uuid: apUUid,

          workflow: {
            action: "DRAFT",
          },
        },
      ],
    };

    try {
      const response = await Digit.NDCService.NDCUpdate({
        tenantId,
        details: payload,
      });

      const responseStatus = String(response?.ResponseInfo?.status || "").toLowerCase();

      if (responseStatus === "successful") {
        dispatch(updateNDCForm("apiData", response));

        onGoNext();

        return {
          isSuccess: true,
          response,
        };
      }

      const backendError = response?.Errors?.[0]?.message || t("NDC_MESSAGE_UPDATE_FAILED");
      setError(backendError);
      setShowToast(true);
      setTimeout(() => setShowToast(false), 4000);

      return {
        isSuccess: false,
        response,
      };
    } catch (error) {
      console.error("NDC update application error:", error);

      const errorMessage = error?.response?.data?.Errors?.[0]?.message || t("NDC_MESSAGE_UPDATE_FAILED");
      setError(errorMessage);
      setShowToast(true);
      setTimeout(() => setShowToast(false), 4000);

      return {
        isSuccess: false,
        error,
      };
    }
  };

  /*
   * =========================================================
   * VALIDATE STEP DATA
   * =========================================================
   *
   * REQUIRED:
   *
   * 1. Reason for Applying
   * 2. Property ID
   * 3. Property Search / Property Details
   * 4. Full Name
   * 5. Email
   * 6. Mobile Number
   * 7. Address
   *
   * OPTIONAL:
   *
   * 1. Remarks
   * 2. Trade License Number
   */

  /**
   * Validates Property Tax, Water, Sewerage, Trade License dues/checks, mandatory
   * applicant fields, and format constraints before allowing Step 1 submission.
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

    /*
     * =======================================================
     * PROPERTY TAX STATUS
     * =======================================================
     */

    if (!data?.cpt?.dues) {
      missingFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_PROPERTY_TAX")} ${cpt?.id || ""}`);
    }

    if (data?.cpt?.dues?.totalAmount > 0) {
      missingFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_PROPERTY_TAX")} ${cpt?.id || ""}`);
    }

    /*
     * =======================================================
     * WATER CONNECTION STATUS
     * =======================================================
     */

    if (propertyDetails?.waterConnection?.length > 0) {
      propertyDetails.waterConnection.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            missingFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_WATER_CONNECTION")} ${value?.connectionNo || ""}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            missingFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_WATER_CONNECTION")} ${value?.connectionNo || ""}`);
          }
        }
      });
    }

    /*
     * =======================================================
     * SEWERAGE CONNECTION STATUS
     * =======================================================
     */

    if (propertyDetails?.sewerageConnection?.length > 0) {
      propertyDetails.sewerageConnection.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            missingFields.push(`${t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_SEWERAGE_CONNECTION")} ${value?.connectionNo || ""}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            missingFields.push(`${t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_SEWERAGE_CONNECTION")} ${value?.connectionNo || ""}`);
          }
        }
      });
    }

    /*
     * =======================================================
     * TRADE LICENSE STATUS
     * =======================================================
     */

    if (propertyDetails?.tradeLicense?.length > 0) {
      propertyDetails.tradeLicense.forEach((value) => {
        if (value?.connectionNo) {
          if (!isBillChecked(value)) {
            const checkMsg =
              t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE") !== "NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE"
                ? t("NDC_MESSAGE_PLEASE_CHECK_STATUS_OF_TRADE_LICENSE")
                : "Please check status of Trade License";
            missingFields.push(`${checkMsg} ${value?.connectionNo || ""}`);
          } else if (Number(value?.billData?.totalAmount || 0) > 0) {
            const payMsg =
              t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE") !== "NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE"
                ? t("NDC_MESSAGE_PLEASE_PAY_DUES_OF_TRADE_LICENSE")
                : "Please pay dues of Trade License";
            missingFields.push(`${payMsg} ${value?.connectionNo || ""}`);
          }
        }
      });
    }

    /*
     * =======================================================
     * REASON FOR APPLYING - REQUIRED
     * =======================================================
     */

    if (!NDCReason?.code) {
      missingFields.push(t("NDC_MESSAGE_NDC_REASON"));
    }

    /*
     * =======================================================
     * PROPERTY ID - REQUIRED
     * =======================================================
     */

    if (!cpt?.id) {
      missingFields.push(t("NDC_MESSAGE_PROPERTY_ID"));
    }

    /*
     * =======================================================
     * PROPERTY SEARCH - REQUIRED
     * =======================================================
     */

    if (!cptDetails || Object.keys(cptDetails).length === 0) {
      missingFields.push(t("NDC_MESSAGE_PLEASE_SEARCH_PROPERTY_ID"));
    }

    /*
     * =======================================================
     * FULL NAME - REQUIRED
     * =======================================================
     */

    if (!propertyDetails?.firstName || !String(propertyDetails.firstName).trim()) {
      missingFields.push(t("REQUIRED_FIELD"));
    }

    /*
     * =======================================================
     * EMAIL - REQUIRED
     * =======================================================
     */

    if (!propertyDetails?.email || !String(propertyDetails.email).trim()) {
      missingFields.push(t("REQUIRED_FIELD"));
    }

    /*
     * =======================================================
     * MOBILE NUMBER - REQUIRED
     * =======================================================
     */

    if (!propertyDetails?.mobileNumber || !String(propertyDetails.mobileNumber).trim()) {
      missingFields.push(t("REQUIRED_FIELD"));
    }

    /*
     * =======================================================
     * ADDRESS - REQUIRED
     * =======================================================
     */

    if (!propertyDetails?.address || !String(propertyDetails.address).trim()) {
      missingFields.push(t("REQUIRED_FIELD"));
    }

    /*
     * =======================================================
     * REMARKS
     * =======================================================
     *
     * OPTIONAL.
     *
     * DO NOT VALIDATE.
     */

    /*
     * =======================================================
     * TRADE LICENSE NUMBER
     * =======================================================
     *
     * OPTIONAL.
     *
     * DO NOT VALIDATE.
     */

    /*
     * =======================================================
     * FORMAT VALIDATIONS
     * =======================================================
     */

    const nameRegex = /^[A-Za-z\s]+(,\s*[A-Za-z\s]+)*$/;

    const emailRegex = /^(?!\.)(?!.*\.\.)[a-zA-Z0-9._%+-]+@[a-zA-Z0-9-]+(\.[a-zA-Z]{2,})+$/;

    const mobileRegex = /^[6-9]\d{9}$/;

    /*
     * =======================================================
     * NAME FORMAT
     * =======================================================
     */

    if (propertyDetails?.firstName && !nameRegex.test(String(propertyDetails.firstName).trim())) {
      invalidFields.push(t("NDC_MESSAGE_FIRST_NAME_ONLY_ALPHABETS_ALLOWED"));
    }

    /*
     * =======================================================
     * EMAIL FORMAT
     * =======================================================
     */

    if (propertyDetails?.email && !emailRegex.test(String(propertyDetails.email).trim())) {
      invalidFields.push(t("NDC_MESSAGE_EMAIL_INVALID_FORMAT"));
    }

    /*
     * =======================================================
     * MOBILE FORMAT
     * =======================================================
     */

    if (propertyDetails?.mobileNumber && !mobileRegex.test(String(propertyDetails.mobileNumber).trim())) {
      invalidFields.push(t("NDC_MESSAGE_MOBILE_NUMBER_MUST_BE_A_VALID_TEN_DIGIT_INDIAN_NUMBER"));
    }

    /*
     * =======================================================
     * RETURN ALL ERRORS
     * =======================================================
     */

    return [...missingFields, ...invalidFields];
  }

  /*
   * =========================================================
   * GO BACK
   * =========================================================
   */

  /**
   * Navigates back to the previous wizard step.
   *
   * @param {Object} data - Current Step 1 form data.
   * @returns {void}
   */
  function onGoBack(data) {
    onBackClick(config.key, data);
  }

  /*
   * =========================================================
   * FORM VALUE CHANGE
   * =========================================================
   */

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

  /*
   * =========================================================
   * CLOSE TOAST
   * =========================================================
   */

  /**
   * Dismisses the validation error toast banner.
   *
   * @returns {void}
   */
  const closeToast = () => {
    setShowToast(false);
    setError("");
  };

  /*
   * =========================================================
   * RENDER
   * =========================================================
   *
   * IMPORTANT:
   *
   * config received by this component is the step config
   * from NewNDCStepForm.js.
   *
   * The actual FormComposer configuration is:
   *
   * config.currStepConfig
   *
   * NOT:
   *
   * config
   *
   * Passing config directly causes:
   *
   * "props.config?.map is not a function"
   */

  return (
    <React.Fragment>
      <FormComposer
        defaultValues={currentStepData}
        config={config?.currStepConfig || []}
        onSubmit={goNext}
        onFormValueChange={onFormValueChange}
        label={t(`${config?.texts?.submitBarLabel || "Next"}`)}
        currentStep={config?.currStepNumber}
        onBackClick={onGoBack}
      />

      {getLoader && <Loader page={true} />}

      {showToast && <Toast isDleteBtn={true} error={true} label={error} onClose={closeToast} />}
    </React.Fragment>
  );
};

export default NewNDCStepFormOne;
