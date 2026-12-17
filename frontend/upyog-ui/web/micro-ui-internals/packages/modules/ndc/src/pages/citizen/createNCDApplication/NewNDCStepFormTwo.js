import "../../../../css/ndc.css";
import React, { useState, useEffect } from "react";
import { useDispatch, useSelector } from "react-redux";
import { FormComposer, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { updateNDCForm } from "../../../redux/actions/NDCFormActions";
import _ from "lodash";

/**
 * Step 2 component of the citizen NDC creation wizard for uploading supporting documents
 * and advancing the draft application.
 *
 * @param {Object} props - Stepper step props.
 * @param {Object} props.config - Step configuration descriptor.
 * @param {Function} props.onGoNext - Handler called when progressing to the next step.
 * @param {Function} props.onBackClick - Handler called when returning to the previous step.
 * @param {Function} props.t - `i18next` translation function.
 * @returns {JSX.Element} Document upload form step.
 */
const NewNDCStepFormTwo = ({ config, onGoNext, onBackClick, t }) => {
  const currentStepData = useSelector((state) =>
    state.ndc.NDCForm.formData && state.ndc.NDCForm.formData[config.key] ? state.ndc.NDCForm.formData[config.key] : {},
  );

  const checkFormData = useSelector((state) => state.ndc.NDCForm.formData || {});

  const dispatch = useDispatch();

  const stateId = Digit.ULBService.getStateId();

  const [showToast, setShowToast] = useState(false);
  const [error, setError] = useState("");

  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const { isLoading, data } = Digit.Hooks.ndc.useNDCDoc(stateId, "NDC", "Documents");

  const id = window.location.pathname.match(/(NDC-[A-Za-z0-9\-_]+)/)?.[1] || window.location.pathname.split("/").pop();

  const user = Digit.UserService.getUser();

  const { isLoading: propertyLoading, data: applicationDetails } = Digit.Hooks.ndc.useSearchEmployeeApplication({ applicationNo: id }, tenantId);

  useEffect(() => {
    if (applicationDetails?.Applications?.length) {
      dispatch(updateNDCForm("responseData", applicationDetails.Applications));
    }
  }, [applicationDetails, dispatch]);

  /**
   * Handle Next button.
   */
  const goNext = async (finaldata) => {

    const missingFields = validation(finaldata);

    if (missingFields.length > 0) {
      setError(`${t("NDC_MESSAGE_" + missingFields[0].replace(".", "_").toUpperCase())}`);

      setShowToast(true);

      setTimeout(() => {
        setShowToast(false);
      }, 3000);

      return;
    }

    const isRealId = id && id.startsWith("NDC-");

    if (isRealId) {
      await updateApplication(finaldata);
    } else {
      onGoNext();
    }
  };

  /**
   * Update an existing NDC application as a `DRAFT` before moving to the Summary step.
   *
   * Using `DRAFT` preserves both `INITIATED` and `CITIZENACTIONREQUIRED` states so final
   * transition (`APPLY` or `SUBMIT`) happens cleanly on Step 3.
   */
  const updateApplication = async (formData) => {
    try {
      const applicant = Digit.UserService.getUser()?.info || {};

      /**
       * Latest updated application state from Redux (`apiData` from Step 1, or initial `responseData`).
       */
      const baseApplication = checkFormData?.apiData?.Applications?.[0] || checkFormData?.responseData?.[0] || {};

      if (!baseApplication?.applicationNo) {
        console.error("NDC update failed: application data is missing.", baseApplication);

        setError(t("NDC_MESSAGE_APPLICATION_DATA_NOT_FOUND"));

        setShowToast(true);

        return;
      }

      /**
       * Build owners array.
       */
      const existingOwners = baseApplication?.owners || [];

      const owners =
        existingOwners.length > 0
          ? existingOwners.map((item) => {
              const obj = JSON.parse(JSON.stringify(item));

              delete obj.status;

              return obj;
            })
          : [
              {
                name: applicant?.name,
                mobileNumber: applicant?.mobileNumber,
                gender: checkFormData?.NDCDetails?.PropertyDetails?.gender,
                emailId: applicant?.emailId,
                type: applicant?.type,
              },
            ];

      /**
       * Build documents array.
       */
      const documents = [];

      const uploadedDocuments = formData?.documents?.documents || [];

      uploadedDocuments.forEach((doc) => {
        if (!doc) {
          return;
        }

        documents.push({
          uuid: doc?.documentUid,
          documentType: doc?.documentType,
          documentAttachment: doc?.fileStoreId || doc?.filestoreId || doc?.documentAttachment,
        });
      });

      /**
       * Updated application.
       *
       * Use DRAFT in Step 2 so Step 3 Summary controls final APPLY / SUBMIT transition.
       */
      const updatedApplication = {
        ...baseApplication,

        workflow: {
          ...baseApplication?.workflow,
          action: "DRAFT",
        },

        action: "DRAFT",

        owners,

        NdcDetails: baseApplication?.NdcDetails,

        Documents: documents,

        active: baseApplication?.active !== undefined ? baseApplication.active : true,

        applicationStatus: baseApplication?.applicationStatus || "INITIATED",
      };

      /**
       * Final payload.
       */
      const payload = {
        Applications: [updatedApplication],
      };

      /**
       * Call NDC update API.
       */
      const response = await Digit.NDCService.NDCUpdate({
        tenantId,
        details: payload,
      });

      /**
       * Successful update.
       */
      if (response?.ResponseInfo?.status === "successful") {
        dispatch(updateNDCForm("apiData", response));

        onGoNext();

        return {
          isSuccess: true,
          response,
        };
      }

      /**
       * Backend error.
       */
      console.error("NDC update failed:", response);

      const backendError = response?.Errors?.[0]?.message || response?.Errors?.[0]?.code || t("NDC_MESSAGE_UPDATE_FAILED");

      setError(backendError);
      setShowToast(true);

      return {
        isSuccess: false,
        response,
      };
    } catch (err) {
      console.error("NDC update API exception:", err);

      setError(err?.message || t("NDC_MESSAGE_UPDATE_FAILED"));

      setShowToast(true);

      return {
        isSuccess: false,
        error: err,
      };
    }
  };

  /**
   * Close toast.
   */
  const closeToast = () => {
    setShowToast(false);
    setError("");
  };

  /**
   * Validate required documents.
   */
  const validation = (documents) => {
    if (isLoading) {
      return [];
    }

    const ndcDocumentsType = data?.NDC?.Documents || [];

    const documentsData = documents?.documents?.documents || [];

    const requiredDocs = ndcDocumentsType
      .filter((doc) => doc?.required)
      .map((doc) => doc?.code)
      .filter(Boolean);

    const uploadedDocs = documentsData.map((doc) => doc?.documentType).filter(Boolean);

    const missingDocs = requiredDocs.filter((requiredDoc) => !uploadedDocs.includes(requiredDoc));

    return missingDocs;
  };

  /**
   * Back button.
   */
  const onGoBack = (formData) => {
    onBackClick(config.key, formData);
  };

  /**
   * Keep Redux state updated.
   */
  const onFormValueChange = (setValue = true, formData) => {
    if (!_.isEqual(formData, currentStepData)) {
      dispatch(updateNDCForm(config.key, formData));
    }
  };

  return (
    <React.Fragment>
      <FormComposer
        defaultValues={currentStepData}
        config={config.currStepConfig}
        onSubmit={goNext}
        onFormValueChange={onFormValueChange}
        label={t(`${config.texts.submitBarLabel}`)}
        currentStep={config.currStepNumber}
        onBackClick={onGoBack}
      />

      {showToast && <Toast isDleteBtn={true} error={true} label={error} onClose={closeToast} />}
    </React.Fragment>
  );
};

export { NewNDCStepFormTwo };
