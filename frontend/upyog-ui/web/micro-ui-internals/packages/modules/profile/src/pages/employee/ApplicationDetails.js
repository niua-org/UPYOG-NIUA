import React, { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useParams } from "react-router-dom";
import { Header, MultiLink } from "@nudmcdgnpm/digit-ui-react-components";
import ApplicationDetailsTemplate from "../../../../templates/ApplicationDetails";
import FamilyMemberCard, { formatFamilyDate, formatFamilyBoolean } from "../../components/FamilyMemberCard";

/**
 * ApplicationDetails component for the Family Service application details page.
 * Loads comprehensive family records, head-of-family information, and individual member cards.
 * Integrates directly with the UPYOG workflow engine for APPROVE and REJECT actions.
 *
 * @param {Object} props - Component properties.
 * @param {string} props.parentRoute - Base route path for navigation and return routes.
 * @returns {React.ReactElement} Application details view.
 */
const ApplicationDetails = ({ parentRoute }) => {
  const { t } = useTranslation();
  const { id: familyId } = useParams();
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const [isLoading, setIsLoading] = useState(true);
  const [familyData, setFamilyData] = useState(null);
  const [appDetailsToShow, setAppDetailsToShow] = useState({});
  const [showToast, setShowToast] = useState(null);
  const [showOptions, setShowOptions] = useState(false);
  const [certificateFileStoreId, setCertificateFileStoreId] = useState(null);


  /**
   * Fetches the family details and formats sections for ApplicationDetailsTemplate:
   * - ES_FAMILY_DETAILS summary
   * - Collapsible FamilyMemberCard per member (with Head of Family badge on head member,
   *   and per-member Income, Vehicle, Property, and Document details)
   * - Optional family-level documents if present at root level
   *
   * @param {Object} [isCancelledRef] - Ref flag from useEffect cleanup to ignore stale responses/errors.
   * @param {boolean} [clearToast=false] - Whether to clear existing toast before fetching.
   */
  const fetchFamilyDetails = async (isCancelledRef, clearToast = false) => {
    if (!familyId) {
      setIsLoading(false);
      setShowToast({ key: "error", error: { message: t("ES_FAMILY_FETCH_FAILED") } });
      return;
    }
    if (!tenantId) {
      setIsLoading(false);
      setShowToast({ key: "error", error: { message: t("ES_FAMILY_FETCH_FAILED") } });
      return;
    }
    try {
      setIsLoading(true);
      if (clearToast) {
        setShowToast(null);
      }

      const response = await Digit.FamilyService.familySearch(tenantId, { familyId });
      if (isCancelledRef?.current) return;

      const found = response?.Families?.[0];

      setFamilyData(found);

      if (found) {
        const memberSections = Array.isArray(found?.members)
          ? found.members.map((m, idx) => ({
              belowComponent: () => (
                <FamilyMemberCard
                  key={m?.id ? m.id : idx}
                  member={m}
                  index={idx}
                  defaultExpanded={idx === 0}
                />
              ),
            }))
          : [];

        // Family-level address sections (one per address) - native template section styling
        const addressSections = (Array.isArray(found?.addressDetails) ? found.addressDetails : []).map((addr, aIdx) => ({
          title: aIdx === 0 ? "ES_FAMILY_ADDRESS_DETAILS" : `${t("ES_FAMILY_ADDRESS_DETAILS")} ${aIdx + 1}`,
          asSectionHeader: true,
          values: [
            { title: "ES_HOUSE_NO", value: addr?.houseNo },
            { title: "ES_ADDRESS_LINE_1", value: addr?.addressLine1 },
            { title: "ES_ADDRESS_LINE_2", value: addr?.addressLine2 },
            { title: "ES_STREET_NAME", value: addr?.streetName },
            { title: "ES_LANDMARK", value: addr?.landmark },
            { title: "ES_LOCALITY", value: addr?.locality },
            { title: "ES_CITY", value: addr?.city },
            { title: "ES_PINCODE", value: addr?.pincode },
            { title: "ES_OWNS_RESIDENCE_PROPERTY", value: formatFamilyBoolean(addr?.ownsResidenceProperty, t) },
            { title: "ES_PROPERTY_OWNERSHIP", value: addr?.propertyOwnership },
            { title: "ES_ELECTRICITY_CONSUMER_NO", value: addr?.electricityConsumerNo },
            { title: "ES_ELECTRICITY_PROVIDER", value: addr?.electricityProvider },
          ],
        }));

        // Family-level documents: root documents + address proof / electricity bill
        const familyDocValues = [];
        const seenFileStoreIds = new Set();
        const pushFamilyDoc = (title, fileStoreId, documentType) => {
          if (!fileStoreId || seenFileStoreIds.has(fileStoreId)) return;
          seenFileStoreIds.add(fileStoreId);
          familyDocValues.push({ title, fileStoreId, documentType });
        };
        (Array.isArray(found?.documents) ? found.documents : []).forEach((doc) =>
          pushFamilyDoc(doc?.documentType ? t(doc.documentType) : t("ES_DOCUMENT"), doc?.filestoreId, doc?.documentType)
        );
        (Array.isArray(found?.addressDetails) ? found.addressDetails : []).forEach((addr) => {
          pushFamilyDoc(t("ES_ADDRESS_PROOF"), addr?.addressProofFilestoreId, "ADDRESS_PROOF");
          pushFamilyDoc(t("ES_ELECTRICITY_BILL"), addr?.electricityBillFilestoreId, "ELECTRICITY_BILL");
        });

        const extraSections = [];
        if (familyDocValues.length > 0) {
          extraSections.push({
            title: "ES_FAMILY_DOCUMENTS",
            asSectionHeader: true,
            additionalDetails: {
              documents: [{ values: familyDocValues }],
            },
          });
        }

        const formatted = {
          applicationNo: found.applicationNo,
          headerStatus: found.applicationStatus,
          applicationData: {
            ...found,
            applicationNumber: found.applicationNo,
          },
          applicationDetails: [
            {
              title: "ES_FAMILY_DETAILS",
              asSectionHeader: true,
              values: [
                { title: "CORE_COMMON_FAMILY_ID", value: found.familyId },
                { title: "HEAD_OF_FAMILY", value: found.headName },
                { title: "ES_FAMILY_CATEGORY", value: found.category },
                { title: "CS_INBOX_STATUS_FILTER", value: found.status },
                { title: "ES_OCCUPATION", value: found.occupation },
                { title: "ES_APPROVAL_DATE", value: found.approvalDate ? formatFamilyDate(found.approvalDate, t) : null }
              ],
            },
            ...addressSections,
            ...memberSections,
            ...extraSections,
          ],
        };

        setAppDetailsToShow(formatted);
      }
    } catch (err) {
      if (isCancelledRef?.current) return;
      console.error("[Family ApplicationDetails] Failed to fetch family details:", err);
      setShowToast({
        key: "error",
        error: { message: t("ES_FAMILY_FETCH_FAILED") },
      });
    } finally {
      if (!isCancelledRef?.current) {
        setIsLoading(false);
      }
    }
  };

  useEffect(() => {
    const isCancelledRef = { current: false };
    fetchFamilyDetails(isCancelledRef, true);
    return () => {
      isCancelledRef.current = true;
    };
  }, [familyId, tenantId]);

  /**
   * Hook retrieving workflow transition actions and history for the family-service business service.
   */
  const workflowDetails = Digit.Hooks.useWorkflowDetails({
    tenantId: familyData?.tenantId ? familyData.tenantId : tenantId,
    id: familyId,
    moduleCode: "family-service",
    role: "FAMILY_APPROVER",
  });

  /**
   * Action submission callback invoked by ApplicationDetailsTemplate when the employee
   * confirms an APPROVE or REJECT workflow action in FamilyActionModal.
   *
   * @param {Object} formData - Update payload containing Family and workflow action.
   * @param {Object} callbacks - Success and error callback handlers.
   */
  const mutate = async (formData, callbacks) => {
    try {
      const actionSelected = formData?.Family?.workflow?.action;
      if (!actionSelected) {
        throw new Error(t("ES_FAMILY_INVALID_ACTION"));
      }

      await Digit.FamilyService.updateFamily(formData, {});

      setShowToast({
        key: "success",
        label:
          actionSelected === "APPROVE"
            ? t("ES_FAMILY_APPROVE_SUCCESS")
            : t("ES_FAMILY_REJECT_SUCCESS"),
      });

      if (callbacks?.onSuccess) {
        callbacks.onSuccess(formData);
      }

      if (workflowDetails?.revalidate) {
        workflowDetails.revalidate();
      }

      fetchFamilyDetails();
    } catch (e) {
      if (callbacks?.onError) {
        callbacks.onError(e);
      }
      const backendError = e?.response?.data?.Errors?.[0]?.message
        ? e.response.data.Errors[0].message
        : e?.message
        ? e.message
        : t("ES_FAMILY_ACTION_FAILED");
      setShowToast({
        key: "error",
        error: { message: backendError },
      });
    }
  };

  /**
   * Closes active toast notification.
   */
  const closeToast = () => {
    setShowToast(null);
  };

  /**
   * Automatically dismisses active toast notifications (5s for errors, 2s otherwise).
   */
  useEffect(() => {
    if (!showToast) return;
    const delay = showToast?.key === "error" ? 5000 : 2000;
    const timer = setTimeout(() => {
      setShowToast(null);
    }, delay);
    return () => clearTimeout(timer);
  }, [showToast]);

  /**
   * It Will Print the Family Certificate, save the fileStoreID so that no need to call
   * Pdf Service Again & Again
   */
  const printCertificate = async () => {
    let fileStoreId = certificateFileStoreId || familyData?.certificateFilestoreId;
    if (!fileStoreId) {
      const response = await Digit.PaymentService.generatePdf(tenantId, { Families: [familyData] }, "family-certificate");
      fileStoreId = response?.filestoreIds?.[0];
      setCertificateFileStoreId(fileStoreId);
    }
    const fileStore = await Digit.PaymentService.printReciept(tenantId, { fileStoreIds: fileStoreId });
    window.open(fileStore[fileStoreId], "_blank");
  };


  let dowloadOptions = [];
  if (familyData?.applicationStatus==="APPROVED")
    dowloadOptions.push({
      label: t("FAMILY_CERTIFICATE"),
      onClick: () => printCertificate(),
  });

  return (
    <div className={`family-application-details-page family-status-${(familyData?.applicationStatus || "").toLowerCase()}`}>
      <div className="employee-application-details family-details-header">
        <Header className="family-header-title">
          {t("FAMILY_APPLICATION_DETAILS")}
        </Header>
         <div> 
        <div>
        {dowloadOptions && dowloadOptions.length > 0 && (
          <MultiLink
            className="multilinkWrapper"
            onHeadClick={() => setShowOptions(!showOptions)}
            displayOptions={showOptions}
            options={dowloadOptions}
            downloadBtnClassName={"employee-download-btn-className"}
            optionsClassName={"employee-options-btn-className"}
          // ref={menuRef}
          />
        )}
      </div>
      </div>
      </div>

      <ApplicationDetailsTemplate
        applicationDetails={appDetailsToShow}
        isLoading={isLoading}
        isDataLoading={isLoading}
        applicationData={
          appDetailsToShow?.applicationData
            ? {
                ...appDetailsToShow.applicationData,
                status: appDetailsToShow.headerStatus,
                channel: undefined,
              }
            : undefined
        }
        mutate={mutate}
        workflowDetails={workflowDetails}
        businessService="family-service"
        moduleCode="family-service"
        showToast={showToast}
        setShowToast={setShowToast}
        closeToast={closeToast}
        timelineStatusPrefix="FAMILY-SERVICE_COMMON_STATUS_"
        forcedActionPrefix="WF_FAMILY"
        statusAttribute="status"
      />
    </div>
  );
};

export default React.memo(ApplicationDetails);
