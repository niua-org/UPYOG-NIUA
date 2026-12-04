import "../../../../css/ndc.css";
import React, { useState } from "react";
import { useDispatch, useSelector } from "react-redux";
import { useLocation } from "react-router-dom";
import { Toast } from "@nudmcdgnpm/digit-ui-react-components";
import NDCSummary from "../../../pageComponents/NDCSummary";
import { resetNDCForm, setNDCStep } from "../../../redux/actions/NDCFormActions";
import { dedupeNdcDetails } from "../../../utils";
import { getRouteInfo, navigateToStep } from "../../../utils/stepNavigation";

/**
 * Step 3 summary and final workflow submission wrapper for the citizen NDC wizard.
 *
 * @param {Object} props - Stepper step props.
 * @param {Object} props.config - Step configuration descriptor.
 * @param {Function} props.onGoNext - Handler invoked after successful final submission.
 * @param {Function} props.onBackClick - Handler invoked to navigate back.
 * @param {Function} props.t - `i18next` translation function.
 * @returns {JSX.Element} Citizen NDC summary step.
 */
const NDCNewFormSummaryStepThreeCitizen = ({ config, onGoNext, onBackClick, t }) => {
  const dispatch = useDispatch();
  const location = useLocation();
  const [errorToast, setErrorToast] = useState("");

  const navigate = Digit.Hooks.useCustomNavigate();

  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const formData = useSelector((state) => state.ndc.NDCForm.formData || {});

  /**
   * Final NDC submission.
   *
   * The final workflow action is APPLY.
   */
  const goNext = async (action) => {
    /**
     * Use APPLY as the default action.
     *
     * This prevents workflow.action from
     * becoming null/undefined.
     */
    const actionStatus = action?.action || "APPLY";

    try {
      const res = await onSubmit(formData, actionStatus);

      if (res?.isSuccess) {
        const applicationNo = res?.response?.Applications?.[0]?.applicationNo;

        navigate(`/upyog-ui/citizen/ndc/response/${applicationNo}`, {
          state: {
            data: res?.response,
            isSuccess: true,
          },
        });
      } else {
        console.error("NDC submission failed:", res?.response);
      }
    } catch (error) {
      console.error("NDC submission error:", error);

      setErrorToast(`Error: ${error?.message || "Something went wrong"}`);
    }
  };

  /**
   * Build final NDC update payload.
   */
  const mapToNDCPayload = (inputData, actionStatus) => {
    /**
     * Existing application is the source
     * of truth.
     */
    const baseApplication = inputData?.responseData?.[0] || inputData?.apiData?.Applications?.[0] || {};

    const applicant = Digit.UserService.getUser()?.info || {};

    /**
     * Existing owners.
     */
    let owners = (inputData?.apiData?.Applications?.[0]?.owners || baseApplication?.owners || []).map((item) => {
      const obj = JSON.parse(JSON.stringify(item));

      delete obj.status;

      return obj;
    });

    /**
     * Fallback owner.
     */
    if (owners.length === 0 && applicant) {
      owners = [
        {
          name: applicant?.name,
          mobileNumber: applicant?.mobileNumber,
          emailId: applicant?.emailId,
          type: applicant?.type,
        },
      ];
    }

    /**
     * Final workflow action.
     *
     * APPLY is the required action for
     * final NDC submission.
     */
    const workflowAction = actionStatus || "APPLY";

    /**
     * Uploaded documents.
     */
    const documents = [];

    const uploadedDocuments = inputData?.DocummentDetails?.documents?.documents || inputData?.documents?.documents || [];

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
     */
    const updatedApplication = {
      ...baseApplication,

      /**
       * IMPORTANT:
       * Workflow action must be APPLY.
       */
      workflow: {
        ...baseApplication?.workflow,
        action: workflowAction,
      },

      /**
       * Keep application action in sync.
       */
      action: workflowAction,

      owners,

      NdcDetails: dedupeNdcDetails(baseApplication?.NdcDetails),

      Documents: documents,

      active: baseApplication?.active !== undefined ? baseApplication.active : true,

      applicationStatus: baseApplication?.applicationStatus || "INITIATED",

      reason: baseApplication?.reason,
    };

    /**
     * Final payload.
     */
    const payload = {
      Applications: [updatedApplication],
    };

    return payload;
  };

  /**
   * Submit NDC update request.
   */
  const onSubmit = async (data, actionStatus) => {
  try {
    /**
     * Never allow null/undefined action.
     */
    const finalAction = actionStatus || "APPLY";

    const finalPayload = mapToNDCPayload(data, finalAction);

    const response = await Digit.NDCService.NDCUpdate({
      tenantId,
      details: finalPayload,
    });

    /**
     * Normalize response status before comparison
     * to avoid case-sensitive matching issues.
     */
    const responseStatus = String(
      response?.ResponseInfo?.status || ""
    ).toLowerCase();

    /**
     * Successful response.
     */
    if (responseStatus === "successful") {
      dispatch(resetNDCForm());

      return {
        isSuccess: true,
        response,
      };
    }

    /**
     * Backend returned an error.
     */
    console.error("NDC update failed:", response);

    return {
      isSuccess: false,
      response,
    };
  } catch (error) {
    console.error("NDC update exception:", error);

    return {
      isSuccess: false,
      error,
    };
  }
};

  /**
   * Back button.
   */
  const onGoBack = (data) => {
    onBackClick(config.key, data);
  };

  /**
   * Navigates directly from a Summary section edit icon to the corresponding step route.
   *
   * @param {number} targetStep - Target step index (`1` for application details, `2` for documents).
   * @returns {void}
   */
  const onEditStep = (targetStep) => {
    const { basePath } = getRouteInfo(location.pathname);
    navigateToStep(targetStep, { basePath, dispatch, navigate, setNDCStep });
  };

  return (
    <React.Fragment>
      <NDCSummary formData={formData} goNext={goNext} onGoBack={onGoBack} onEditStep={onEditStep} />
      {errorToast && <Toast error={true} label={errorToast} onClose={() => setErrorToast("")} />}
    </React.Fragment>
  );
};

export { NDCNewFormSummaryStepThreeCitizen };
