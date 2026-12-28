import React, { useLayoutEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import CitizenVerification from "./CitizenVerification";
import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import SVSavedAddress from "../../citizen/Create/SVSavedAddress";
import { getAddressReferences, isSavedAddressId, loadCitizenProfile } from "../../../utils/citizenProfile";
import SVApplyForm from "../../citizen/Create/SVApplyForm";
import SVApplicationStep from "../../citizen/Create/SVApplicationStep";
import { Config } from "../../../config/config";

const employeeSteps = ["SV_REQ_SCREEN_LABEL", "SV_VERIFY_CITIZEN", "SV_VENDOR_DETAILS", "SV_SUMMARY_PAGE"];

// parent component index page for employee which will set ui forms through config
const SVEmpCreate = ({ parentRoute }) => {

  const queryClient = useQueryClient();
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const basePath = pathname.split("/").slice(0, pathname.split("/").indexOf("apply") + 1).join("/");
  
  const [params, setParams, clearParams] = Digit.Hooks.useSessionStorage("SV_EMP_CREATES", {});
  const [submissionStarted, setSubmissionStarted] = useState(false);
  const citizen = params?.verifiedCitizen;
  const sections = Config.flatMap(({ body }) => body.filter(({ hideInCitizen }) => !hideInCitizen));
  const documents = sections.find(({ route }) => route === "info");
  const formSections = sections.filter(({ route }) => route !== "info");
  const currentRoute = pathname.slice(basePath.length + 1).split("/")[0];
  const initialSection = formSections.find(({ route }) => route === currentRoute)?.key;
  const isVendorDetailsRoute = currentRoute === "booking-details" || !!initialSection;
  const profileTenant = Digit.ULBService.getCurrentTenantId();
  const profileQuery = useQuery({
    queryKey: ["svEmployeeCitizenProfile", profileTenant, citizen?.uuid],
    queryFn: () => loadCitizenProfile(citizen.uuid, profileTenant, { addressOnly: true }),
    enabled: !!citizen?.uuid && !!profileTenant && isVendorDetailsRoute,
    retry: false,
  });
  const addresses = [...new Map((profileQuery.data?.addresses || [])
    .filter(({ id }) => isSavedAddressId(id)).map((address) => [String(address.id), address])).values()];

  const resetApplication = () => {
    clearParams();
    queryClient.invalidateQueries("SV_EMP_CREATE");
    ["CategoryDocument", "vendingApplicationID", "ApplicationId", "Response"].forEach((key) => sessionStorage.removeItem(key));
  };

  const initialRoute = useRef(currentRoute);
  useLayoutEffect(() => {
    if (currentRoute === "" || (currentRoute === "info" && initialRoute.current === "info")) {
      resetApplication();
    }
    initialRoute.current = null;
  }, [currentRoute, queryClient]);

  const svcreate = () => {
    if (!citizen?.uuid) return;
    setSubmissionStarted(true);
    navigate(`${basePath}/acknowledgement`, { replace: true });
  };

  const selectCitizen = (account) => {
    if (citizen?.uuid) return;
    setParams({
      verifiedCitizen: account,
      profileReferences: { vendorUuid: account.uuid },
    });
  };

  const SVCheckPage = Digit.ComponentRegistryService.getComponent("CheckPage");
  const SVAcknowledgement = Digit.ComponentRegistryService.getComponent("SVAcknowledgement");
  const RequiredDocuments = Digit.ComponentRegistryService.getComponent(documents.component);
  const userType = Digit.UserService.getUser().info.type;

  const renderSection = ({ component, texts, inputs, key }, review) => {
    const Component = typeof component === "string" ? Digit.ComponentRegistryService.getComponent(component) : component;
    const renderForm = (addressValues) => (
      <Component
        config={{
          texts: { ...texts, header: undefined, submitBarLabel: undefined },
          inputs,
          key,
          inAccordion: true,
          registerReview: review.register,
          hideSameAsPermanent: key === "correspondenceAddress" && !!addressValues,
        }}
        onSelect={review.collect}
        onAddressChange={key === "address" ? review.setPermanentAddress : undefined}
        t={t}
        formData={{
          ...params,
          ...(addressValues && { [key]: addressValues }),
          ...(key === "correspondenceAddress" && review.permanentAddress ? { address: review.permanentAddress } : {}),
        }}
        profileVendorFields={key === "owner" && citizen ? {
          vendorName: citizen.name,
          mobileNumber: citizen.mobileNumber,
          ...(citizen.emailId ? { email: citizen.emailId } : {}),
          ...(citizen.dob ? { vendorDateOfBirth: citizen.dob } : {}),
        } : undefined}
        userType={userType}
      />
    );
    if (addresses.length && (key === "address" || key === "correspondenceAddress")) {
      const addressType = key === "address" ? "PERMANENT" : "CORRESPONDENCE";
      const defaultAddress = addresses.find((address) => (address.addressType || address.type) === addressType);
      const savedValue = params[key] || (defaultAddress && { savedAddressId: defaultAddress.id });
      return <SVSavedAddress addresses={addresses} section={key} savedValue={savedValue} review={review} renderForm={renderForm} t={t} />;
    }
    return renderForm();
  };

  const verificationPath = `${basePath}/verify-citizen`;
  const vendorDetails = citizen?.uuid ? (
    <SVApplicationStep step={2} steps={employeeSteps} t={t}>
      {profileQuery.isLoading ? <Loader /> : <SVApplyForm key={citizen.uuid}
        sections={formSections}
        initialSection={initialSection}
        renderSection={renderSection}
        onReview={(values) => {
          setParams({ ...params, ...values, profileReferences: getAddressReferences(citizen.uuid, values) });
          navigate(`${basePath}/check`);
        }}
        t={t}
      />}
    </SVApplicationStep>
  ) : <Navigate to={verificationPath} replace />;


  return (
    <Routes>
      <Route path="info" element={
        <SVApplicationStep step={0} steps={employeeSteps} t={t}>
          <RequiredDocuments t={t} applicationWizard onSelect={() => navigate(verificationPath)} />
        </SVApplicationStep>
      } />
      <Route path="verify-citizen" element={
        <SVApplicationStep step={1} steps={employeeSteps} t={t}>
          <CitizenVerification citizen={citizen} onChange={selectCitizen} t={t}
            onContinue={() => navigate(`${basePath}/booking-details`)} />
        </SVApplicationStep>
      } />
      <Route path="booking-details" element={vendorDetails} />
      {formSections.map(({ route }) => <Route key={route} path={route} element={vendorDetails} />)}

      <Route 
        path="check" 
        element={
          citizen?.uuid ? <SVApplicationStep step={3} steps={employeeSteps} t={t}>
            <SVCheckPage onSubmit={svcreate} value={params} applicationWizard />
          </SVApplicationStep> : <Navigate to={verificationPath} replace />
        }
      />
      <Route 
        path="acknowledgement" 
        element={citizen || submissionStarted
          ? <SVAcknowledgement data={params} onSuccess={resetApplication} applicationWizard />
          : <Navigate to={verificationPath} replace />}
      />
      <Route 
        path="*" 
        element={<Navigate to={`${basePath}/info`} replace />}
      />
    </Routes>
  );
};

export default SVEmpCreate;