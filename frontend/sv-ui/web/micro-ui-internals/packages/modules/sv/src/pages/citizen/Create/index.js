import SVSavedAddress from "./SVSavedAddress";
import React, { useLayoutEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Route, Routes, useLocation, Navigate } from "react-router-dom";
import { Loader, Toast } from "@nudmcdgnpm/digit-ui-react-components";
import { Config, citizenConfig } from "../../../config/config";
import SVApplicationStep from "./SVApplicationStep";
import SVApplyForm from "./SVApplyForm";
import { getCitizenProfileChanges, isSavedAddressId, loadCitizenProfile, prefillCitizenProfile, saveCitizenProfileChanges } from "../../../utils/citizenProfile";
/**
 * Main Parent Component which is handling all the sub / Child components 
 * in this page it is taking config file to render all the componets one by one and also 
 * with the help of config this parent component knows which file have to render first.
 * 
 * It is saving all the filled data in session page by page and extracting it inside params and sending in every component
 * through formdata.
 * 
 * This page also handles the Routing of Check page and Acknowledgement page
 */
const SVCreate = ({ parentRoute }) => {
  const queryClient = useQueryClient();
  const { t } = useTranslation();
  const { pathname, state } = useLocation();
  const history = Digit.Hooks.useCustomNavigate();
  const stateId = Digit.ULBService.getStateId();
  let config = [];
  const [documentsStep, detailsStep, summaryStep] = citizenConfig;
  const [savedParams, setParams, clearParams] = Digit.Hooks.useSessionStorage("SV_CREATES", {});

  const FLOW_SEGMENTS = ["apply", "edit", "renew-application"];
  const pathParts = pathname.split("/");
  const flowIndex = pathParts.findIndex((seg) => FLOW_SEGMENTS.includes(seg));
  const basePath = flowIndex !== -1 ? pathParts.slice(0, flowIndex + 1).join("/") : pathParts.slice(0, -1).join("/");

  const isNewApplication = pathParts[flowIndex] === "apply";
  const user = Digit.UserService.getUser()?.info;
  const profileTenant = user?.tenantId || stateId;
  const profileQuery = useQuery({
    queryKey: ["svCitizenProfile", profileTenant, user?.uuid],
    queryFn: () => loadCitizenProfile(user.uuid, profileTenant),
    enabled: isNewApplication && !!user?.uuid,
    retry: false,
  });
  const profile = profileQuery.data;
  const profileDefaults = profile ? prefillCitizenProfile(profile) : {};
  const profileVendorFields = Object.fromEntries(
    Object.entries(profileDefaults.owner?.vendorDetails || {}).filter(([, value]) => value)
  );
  const params = savedParams?.owner?.vendorDetails ? {
    ...savedParams,
    owner: {
      ...savedParams.owner,
      vendorDetails: { ...savedParams.owner.vendorDetails, ...profileVendorFields },
    },
  } : savedParams;
  const consentDialog = useRef(null);
  const consentInProgress = useRef(false);
  const [savingProfile, setSavingProfile] = useState(false);
  const [addressError, setAddressError] = useState(null);
  const [profileError, setProfileError] = useState(false);


  const vendingApplicationNo=sessionStorage.getItem("vendingApplicationID")?sessionStorage.getItem("vendingApplicationID"):null;
  const { data: vendingApplicationData, isLoading: vendingDetailsLoading } = Digit.Hooks.sv.useSvSearchApplication(
    {
      tenantId:Digit.ULBService.getCitizenCurrentTenant(true),
      detail: true,
      filters: { applicationNumber: vendingApplicationNo, isDraftApplication: false },
    },
    { enabled: !!vendingApplicationNo },
  );
  const vendingData = vendingApplicationData?.SVDetail?.[0];
  useLayoutEffect(() => {
    if (isNewApplication || !vendingData) return;
    const vendor = vendingData.vendorDetail?.find(({ relationshipType }) => relationshipType === "VENDOR");
    const spouse = vendingData.vendorDetail?.find(({ relationshipType }) => relationshipType === "SPOUSE");
    const dependents = vendingData.vendorDetail?.filter(({ relationshipType }) => relationshipType === "DEPENDENT") || [];
    const ids = {
      ApplicationId: vendingData.applicationId,
      applicationStatus: vendingData.applicationStatus,
      addressIdOne: vendingData.addressDetails?.[0]?.addressId,
      addressIdTwo: vendingData.addressDetails?.[1]?.addressId,
      vendorIds: vendingData.addressDetails?.[0]?.vendorId,
      bankIds: vendingData.bankDetail?.id,
      venId: vendor?.id,
      spouseId: spouse?.id,
    };
    Object.entries(ids).forEach(([key, id]) => {
      if (id != null) sessionStorage.setItem(key, id);
      else sessionStorage.removeItem(key);
    });
    sessionStorage.setItem("dependentIds", JSON.stringify(dependents.map(({ id }) => id)));
  }, [isNewApplication, vendingData]);

  const { data: vendingDraftData, isLoading: vendingDraftLoading } = Digit.Hooks.sv.useSvSearchApplication(
    {
      tenantId:Digit.ULBService.getCitizenCurrentTenant(true),
      filters: {isDraftApplication:true} ,
    },
  );

  const vending_draft_data=vendingDraftData?.SVDetail?.[0]

  const goNext = (skipStep, index, isAddMultiple, key) => {  
    let currentPath = pathname.split("/").pop(),
      lastchar = currentPath.charAt(currentPath.length - 1),
      isMultiple = false,
      nextPage;

    if (Number(parseInt(currentPath)) || currentPath == "0" || currentPath == "-1") {
      if (currentPath == "-1" || currentPath == "-2") {
        currentPath = pathname.slice(0, -3);
        currentPath = currentPath.split("/").pop();
        isMultiple = true;
      } else {
        currentPath = pathname.slice(0, -2);
        currentPath = currentPath.split("/").pop();
        isMultiple = true;
      }
    } else {
      isMultiple = false;
    }

    if (!isNaN(lastchar)) {
      isMultiple = true;
    }

    let { nextStep = {} } = config.find((routeObj) => routeObj.route === currentPath) || {};

    let redirectWithHistory = (url) => history(url);
    let replaceWithHistory = (url) => history(url, { replace: true });

    if (skipStep) {
      redirectWithHistory = replaceWithHistory;
    }

    if (isAddMultiple) {
      nextStep = key;
    }

    if (isNewApplication && currentPath === documentsStep.route) {
      return redirectWithHistory(`${basePath}/${documentsStep.nextStep ?? detailsStep.route}`);
    }

    if (nextStep === null) {
      return redirectWithHistory(`${basePath}/check`);
    }

    if (!isNaN(nextStep?.split("/").pop())) {
      nextPage = `${nextStep}`;
    }
     else {
      nextPage = isMultiple && nextStep !== "map" ? `${nextStep}/${index}` : `${nextStep}`;
    }
    if (currentPath === nextPage) {
      return;
    }

    redirectWithHistory(`${basePath}/${nextPage}`);
  };

  if(params && Object.keys(params).length>0 && window.location.href.includes("/info") && sessionStorage.getItem("docReqScreenByBack") !== "true")
    {
      clearParams();
      queryClient.invalidateQueries({ queryKey: ["SV_CREATES"] });
    }

  /**
   * Stores the submission data and opens the acknowledgement route.
   * @param {Object} profileReferences Vendor UUID and any selected saved address IDs.
   * @param {Object} [applicationProfileChanges] Demographic changes saved only on this application.
   * @returns {void}
   */
  const submitApplication = (profileReferences, applicationProfileChanges) => {
    setParams({ ...params, profileReferences, applicationProfileChanges });
    history(`${basePath}/acknowledgement`, { replace: true });
  };

  /**
   * Checks required address fields before submission and requests profile consent
   * only when the citizen added demographic information.
   * @returns {void}
   */
  const svcreate = () => {
    if (!isNewApplication) {
      history(`${basePath}/acknowledgement`, { replace: true });
      return;
    }
    if (profileQuery.isFetching || consentInProgress.current) return;
    const incompleteAddressSection = (!params.address?.savedAddressId && (!params.address?.landmark?.trim() || !params.address?.streetName?.trim()))
      ? "address-details"
      : (!params.correspondenceAddress?.savedAddressId && !(params.correspondenceAddress?.isAddressSame && params.address?.savedAddressId) && (!params.correspondenceAddress?.clandmark?.trim() || !params.correspondenceAddress?.cstreetName?.trim())) && "correspondence-address-details";
    if (incompleteAddressSection) {
      const permanent = incompleteAddressSection === "address-details";
      const address = permanent ? params.address : params.correspondenceAddress;
      const missingLandmark = !(permanent ? address?.landmark : address?.clandmark)?.trim();
      setAddressError(missingLandmark ? "SV_ADDRESS_LANDMARK_REQUIRED" : "SV_ADDRESS_STREET_NAME_REQUIRED");
      history(`${basePath}/${incompleteAddressSection}`, { state: { reviewSection: incompleteAddressSection } });
      return;
    }
    const changes = profile && getCitizenProfileChanges(profile, params);
    if (changes && Object.keys(changes.demographics).length > 0) {
      setProfileError(false);
      consentDialog.current?.showModal();
      return;
    }
    submitApplication(changes?.references || { vendorUuid: user?.uuid });
  };

  /**
   * Saves demographic changes to the profile with consent, or includes them only
   * in the application when the citizen declines.
   * @param {boolean} consented Whether the citizen agreed to update their profile.
   * @returns {Promise<void>}
   */
  const resolveConsent = async (consented) => {
    if (!profile || consentInProgress.current) return;
    const changes = getCitizenProfileChanges(profile, params);
    if (!consented) {
      consentDialog.current?.close();
      submitApplication(changes.references, changes.demographics);
      return;
    }

    consentInProgress.current = true;
    setSavingProfile(true);
    setProfileError(false);
    try {
      const references = await saveCitizenProfileChanges(profile, changes, profileTenant);
      consentDialog.current?.close();
      queryClient.invalidateQueries({ queryKey: ["svCitizenProfile", profileTenant, user.uuid] });
      submitApplication(references);
    } catch {
      setProfileError(true);
      await profileQuery.refetch();
    } finally {
      consentInProgress.current = false;
      setSavingProfile(false);
    }
  };

  function handleSelect(key, data, skipStep, index, isAddMultiple = false) {
    if (key === "owners") {
      let owners = params.owners || [];
      owners[index] = data;
      setParams({ ...params, ...{ [key]: [...owners] } });
    } else if (key === "units") {
      let units = params.units || [];
      units = data;
      setParams({ ...params, units });
    } else {
      setParams({ ...params, ...{ [key]: { ...params[key], ...data } } });
    }
    goNext(skipStep, index, isAddMultiple, key);
  }

  const handleSkip = () => {};
  const handleMultiple = () => {};

  const onSuccess = () => {
    clearParams();
    // Updated: TanStack Query v5 requires invalidateQueries to accept an object with queryKey instead of a direct string.
    queryClient.invalidateQueries({ queryKey: ["SV_CREATES"] });
    sessionStorage.removeItem("CategoryDocument");
    sessionStorage.removeItem("vendingApplicationID");
    sessionStorage.removeItem("ApplicationId");
    sessionStorage.removeItem("applicationStatus");
    sessionStorage.removeItem("Response");
    sessionStorage.removeItem("addressIdOne");
    sessionStorage.removeItem("addressIdTwo");
    sessionStorage.removeItem("vendorIds");
    sessionStorage.removeItem("bankIds");
    sessionStorage.removeItem("venId");
    sessionStorage.removeItem("spouseId");
    sessionStorage.removeItem("dependentIds");
  };
  
  let commonFields = Config;
  commonFields.forEach((obj) => {
    config = config.concat(obj.body.filter((a) => !a.hideInCitizen));
  });
  
  config.indexRoute = documentsStep.route;

  const SVCheckPage = Digit?.ComponentRegistryService?.getComponent("CheckPage");
  const SVAcknowledgement = Digit?.ComponentRegistryService?.getComponent("SVAcknowledgement");

  const formRoutes = isNewApplication ? detailsStep.body : config.filter(({ route }) => route !== config.indexRoute);
  const currentSection = pathParts[flowIndex + 1];
  const sectionIndex = formRoutes.findIndex(({ route }) => route === currentSection);
  const renderStep = (step, content) =>
    isNewApplication ? <SVApplicationStep step={step} t={t} steps={citizenConfig.map(({ head }) => head)}>{content}</SVApplicationStep> : content;

  const renderSection = ({ component, texts, inputs, key }, review = null) => {
    const inAccordion = !!review;
    const Component = typeof component === "string" ? Digit.ComponentRegistryService.getComponent(component) : component;
    const renderForm = (addressValues) => (
      <Component
        key={key}
        config={{
          texts: inAccordion ? { ...texts, header: undefined, submitBarLabel: undefined } : texts,
          inputs,
          key,
          inAccordion,
          registerReview: review?.register,
          hideSameAsPermanent: key === "correspondenceAddress" && !!addressValues,
        }}
        onSelect={review?.collect || handleSelect}
        onAddressChange={key === "address" ? review?.setPermanentAddress : undefined}
        onSkip={handleSkip}
        t={t}
        formData={{
          ...(isNewApplication && !vending_draft_data ? profileDefaults : {}),
          ...params,
          ...(addressValues && { [key]: addressValues }),
          ...(key === "correspondenceAddress" && review?.permanentAddress ? { address: review.permanentAddress } : {}),
        }}
        onAdd={handleMultiple}
        profileVendorFields={key === "owner" ? profileVendorFields : undefined}
        userType={Digit.UserService.getUser().info.type}
        editdata={isNewApplication ? {} : vendingData}
        previousData={addressValues === undefined ? vending_draft_data : undefined}
        applicationWizard={isNewApplication && !inAccordion}
      />
    );
    if (inAccordion && isNewApplication && (key === "address" || key === "correspondenceAddress")) {
      const addresses = [...new Map((profile?.addresses || []).filter(({ id }) => isSavedAddressId(id)).map((address) => [address.id, address])).values()];
      if (addresses.length) {
        const addressType = key === "address" ? "PERMANENT" : "CORRESPONDENCE";
        const draftAddress = vending_draft_data?.addressDetails?.find((address) => address.addressType === addressType);
        const matchingAddress = draftAddress && addresses.find((address) =>
          String(address.id) === String(draftAddress.addressId) ||
          (address.address && address.address === draftAddress.addressLine1 && String(address.pinCode) === String(draftAddress.pincode))
        );
        const defaultAddress = matchingAddress || addresses.find((address) => (address.addressType || address.type) === addressType);
        const savedValue = params[key] || (draftAddress?.isAddressSame ? { isAddressSame: true }
          : defaultAddress ? { savedAddressId: defaultAddress.id } : undefined);
        return <SVSavedAddress addresses={addresses} section={key} savedValue={savedValue} review={review} renderForm={renderForm} t={t} />;
      }
    }
    return renderForm();

  };

  if (!isNewApplication && vendingDetailsLoading) return <Loader />;

  return (
    <>
      <Routes>
        {config.map((section) => {
          const isDocuments = section.route === config.indexRoute;
          if (isNewApplication && !isDocuments) return null;
          return (
            <Route
              path={section.route}
              key={section.route}
              element={isDocuments ? renderStep(0, renderSection(section)) : renderSection(section)}
            />
          );
        })}
        {isNewApplication && (currentSection === detailsStep.route || sectionIndex >= 0) && (
          <Route
            path={currentSection === detailsStep.route ? detailsStep.route : ":section"}
            element={renderStep(1,
              profileQuery.isLoading || vendingDraftLoading ? <Loader /> : <SVApplyForm
                sections={formRoutes}
                initialSection={sectionIndex > 0 || state?.reviewSection ? formRoutes[sectionIndex]?.key : undefined}
                renderSection={renderSection}
                onReview={(values) => {
                  setParams({ ...params, ...values });
                  history(`${basePath}/${detailsStep.nextStep ?? summaryStep.route}`);
                }}
                t={t}
              />
            )}
          />
        )}

        <Route
          path="check/:isPayment?"
          element={renderStep(2,
            <>
              {isNewApplication && profileQuery.isError && !profile && (
                <p className="sv-citizen-application-notice" role="status">{t("SV_PROFILE_UNAVAILABLE")}</p>
              )}
              <SVCheckPage
                onSubmit={svcreate}
                value={params}
                applicationWizard={isNewApplication}
                editdata={pathname.includes("apply") ? {} : vendingData}
                renewalData={pathname.includes("apply") ? {} : vendingData}
              />
              {isNewApplication && profile && (
                <dialog
                  className="sv-citizen-dialog sv-profile-consent"
                  ref={consentDialog}
                  aria-labelledby="sv-profile-consent-title"
                  aria-describedby="sv-profile-consent-description"
                  onCancel={(event) => { if (consentInProgress.current) event.preventDefault(); }}
                >
                  <header className="sv-citizen-dialog-header">
                    <h2 id="sv-profile-consent-title">{t("SV_PROFILE_CONSENT_TITLE")}</h2>
                  </header>
                  <div className="sv-citizen-dialog-body">
                    <p id="sv-profile-consent-description">{t("SV_PROFILE_CONSENT_MESSAGE")}</p>
                    {profileError && <p className="sv-profile-consent-error" role="alert">{t("SV_PROFILE_UPDATE_FAILED")}</p>}
                  </div>
                  <footer className="sv-profile-consent-actions">
                    <button type="button" disabled={savingProfile} onClick={() => resolveConsent(false)}>
                      {t("SV_PROFILE_CONSENT_NO")}
                    </button>
                    <button className="sv-profile-consent-primary" type="button" disabled={savingProfile} onClick={() => resolveConsent(true)}>
                      {t("SV_PROFILE_CONSENT_YES")}
                    </button>
                  </footer>
                </dialog>
              )}
            </>
          )}
        />
        <Route
          path="acknowledgement"
          element={
            <SVAcknowledgement
              data={params}
              onSuccess={onSuccess}
            />
          }
        />
        <Route
          path="*"
          element={<Navigate to={`${config.indexRoute}`} replace />}
        />
      </Routes>
      {addressError && <Toast error label={t(addressError)} onClose={() => setAddressError(null)} />}
    </>
  );
};

export default SVCreate;
