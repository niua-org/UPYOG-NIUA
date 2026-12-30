import { Loader, Timeline } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useQueryClient } from "@tanstack/react-query";
import { Navigate, Route, Routes, useLocation, useParams } from "react-router-dom";
import { commonConfig } from "../../../config/Create/citizenconfig";
import { GCApiToFormData, GCApiToFormParams } from "../../../utils";
import CheckPage from "../Create/CheckPage";
import GCAcknowledgement from "../Create/GCAcknowledgement";

/**
 * GCEdit Component — GC Edit Wizard
 *
 * Handles the edit flow for an existing GC application in an editable status.
 * Flow:
 *  - Reads applicationNo from URL params
 *  - Searches the existing application via API
 *  - Pre-fills the wizard form using session storage
 *  - Submits updated payload via GC update service
 *  - Handles workflow actions (resubmit via "EDIT" action) for applications in "EDIT_APPLICATION" status
 *
 * Reuses the same wizard config and check/acknowledgement pages from the create flow.
 */
const GCEdit = () => {
  const queryClient = useQueryClient();
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const navigate = Digit.Hooks.useCustomNavigate();
  const stateId = Digit.ULBService.getStateId();

  const { applicationNo: applicationNoParam } = useParams();
  const applicationNo = useMemo(
    () => decodeURIComponent(applicationNoParam || ""),
    [applicationNoParam]
  );

  const tenantId =
    Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const { data: commonFieldsData, isLoading: isCommonLoading } = Digit.Hooks.pt.useMDMS(
    stateId,
    "PropertyTax",
    "CommonFieldsConfig"
  );

  const { data: gcData, isLoading: isSearchLoading } = Digit.Hooks.gc.useGCSearch({
    tenantId,
    data: {
      searchCriteria: {
        applicationNumber: [applicationNo],
        applicationNo: applicationNo,
      },
    },
    filters: { applicationNumber: applicationNo, applicationNo: applicationNo },
  }, { enabled: !!applicationNo, cacheTime: 0, staleTime: 0 });

  const applicationList = gcData?.garbageApplications || [];
  const application = applicationList.length > 0 ? applicationList[0] : null;


  // IMPORTANT: keep wizard logic identical to Create, but with a different session storage key
  const [params, setParams, clearParams] = Digit.Hooks.useSessionStorage("GC_Edit", {});

  const config = useMemo(() => {
    let c = [];
    commonConfig.forEach((obj) => {
      c = c.concat(obj.body.filter((a) => !a.hideInCitizen && a.route !== "info"));
    });
    c.indexRoute = "garbage-propertyLocation";
    return c;
  }, []);

  const goNext = (skipStep, index, isAddMultiple, key) => {
    let currentPath = pathname.split("/").pop(),
      lastchar = currentPath.charAt(currentPath.length - 1),
      isMultiple = false,
      nextPage;

    if (Number.parseInt(currentPath)) {
      isMultiple = false;
    }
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
    if (!Number.isNaN(lastchar)) {
      isMultiple = true;
    }

    let { nextStep = {} } = config.find((routeObj) => routeObj.route === currentPath);

    let redirectWithHistory = (to, state) => navigate(to, state != null ? { state } : undefined);
    if (skipStep) {
      redirectWithHistory = (to, state) =>
        navigate(to, state != null ? { replace: true, state } : { replace: true });
    }

    if (isAddMultiple) {
      nextStep = key;
    }

    if (nextStep === null) {
      return redirectWithHistory(`check`);
    }

    if (!Number.isNaN(nextStep.split("/").pop())) {
      nextPage = `${nextStep}`;
    } else {
      nextPage = isMultiple && nextStep !== "map" ? `${nextStep}/${index}` : `${nextStep}`;
    }

    redirectWithHistory(nextPage);
  };

  const initialized = React.useRef(null);
  const [isEditFormReady, setIsEditFormReady] = useState(false);

  useEffect(() => {
    if (!application || initialized.current === application.applicationNo) return;
    initialized.current = application.applicationNo;
    let cancelled = false;

    const loadEditForm = async () => {
      const formParams = GCApiToFormParams(application, t);
      const gcResponse = await Digit.GCServices.search({
        tenantId,
        data: {
          searchCriteria: {
            tenantId,
            propertyId: [application.propertyId],
          },
        },
      });
      const editingApplicationNos = [
        application.applicationNo,
        ...application.childGarbageApplications.map((child) => child.applicationNo),
      ];
      formParams.gcpropertylocdetails.existingApplications = gcResponse.garbageApplications.filter(
        (app) =>
          app.applicationNo &&
          app.status !== "REJECTED" &&
          app.connectionStatus !== "PERMANENTLY_DISCONNECTED" &&
          !editingApplicationNos.includes(app.applicationNo)
      );
      if (!cancelled) {
        Digit.SessionStorage.set("GC_Edit", formParams);
        setParams(formParams);
        setIsEditFormReady(true);
      }
    };

    loadEditForm();
    return () => {
      cancelled = true;
    };
  }, [application, setParams, t, tenantId]);

  const handleSubmit = async () => {
    try {
      const formdata = GCApiToFormData(application, params);
      const applicationStatus = application?.status;

      if (applicationStatus === "EDIT_APPLICATION") {
        formdata.workflow = {
          action: "EDIT",
          comments: "Application resubmitted by citizen",
          assignes: [],
        };
      }

      const payload = { garbageApplications: [formdata] };
      const updateResponse = await Digit.GCServices.update(payload, tenantId);

      clearParams();
      queryClient.invalidateQueries("GC_Edit");

      navigate("acknowledgement", {
        state: {
          data: updateResponse,
          isSuccess: true,
        },
      });
    } catch (error) {
      console.error("GC edit update error:", error);
      navigate("acknowledgement", {
        state: {
          data: null,
          isSuccess: false,
          error,
        },
      });
    }
  };

  function handleSelect(key, data, skipStep, index, isAddMultiple = false) {
    if (typeof key !== "string") {
      return;
    }
    let nextParams;
    if (key === "owner") {
      nextParams = {
        ...params,
        owner: { ...params.owner, ...data },
      };
    } else if (key === "owners") {
      const owners = [...(params.owners || [])];
      owners[index] = data;
      nextParams = { ...params, owners };
    } else if (key === "units") {
      nextParams = { ...params, units: data };
    } else if (key === "gcpropertylocdetails") {
      let ownerUpdate = {};
      if (data?.ownerInfo) {
        const o = data.ownerInfo;
        const genderVal = o.gender || "";
        const relVal = o.relationship || "";
        ownerUpdate = {
          applicantName: o.name || "",
          mobileNumber: o.mobileNumber || "",
          emailId: o.emailId || "",
          gender: genderVal ? (typeof genderVal === "object" ? genderVal : { code: genderVal, i18nKey: genderVal, name: genderVal }) : "",
          guardianName: o.fatherOrHusbandName || "",
          alternateNumber: o.altContactNumber || "",
          relationShipType: relVal ? (typeof relVal === "object" ? relVal : { name: relVal, code: String(relVal).toUpperCase(), i18nKey: `COMMON_${String(relVal).toUpperCase()}` }) : ""
        };
      }
      const currentAddress = params.address || {};
      const addressUpdate = {
        fullAddress: data?.fullAddress || "",
        pincode: data?.pincode || "",
        city: data?.city || "",
        locality: data?.locality || "",
        streetName: data?.streetName || "",
        houseNo: data?.houseNo || "",
        landmark: data?.landmark || "",
        houseName: data?.houseName || "",
        addressLine1: data?.addressline1 || "",
        addressLine2: data?.addressline2 || "",
        addressType: currentAddress.addressType || { name: "Permanent", code: "PERMANENT", i18nKey: "COMMON_ADDRESS_TYPE_PERMANENT" }
      };
      nextParams = {
        ...params,
        gcpropertylocdetails: { ...params.gcpropertylocdetails, ...data },
        address: { ...(params.address || {}), ...addressUpdate },
        ...(Object.keys(ownerUpdate).length > 0 ? { owner: { ...(params.owner || {}), ...ownerUpdate } } : {})
      };
    } else {
      nextParams = {
        ...params,
        [key]: { ...params[key], ...data },
      };
    }

    // Persist synchronously. Navigation immediately after this handler must not
    // depend on React having processed the queued state update.
    Digit.SessionStorage.set("GC_Edit", nextParams);
    setParams(nextParams);
    goNext(skipStep, index, isAddMultiple, key);
  }

  const isLoading = isCommonLoading || isSearchLoading || (application && !isEditFormReady);
  if (isLoading) return <Loader />;

  if (!application) {
    return <div>{t("GC_APPLICATION_NOT_FOUND")}</div>;
  }

  return (
    <div className="gc-wizard-container">
      <Timeline config={config} />
      <Routes>
        {config.filter(r => r.route !== "check").map((routeObj, index) => {
          const { component, texts, inputs, key, additionaFields, labels, disableFields } = routeObj;
          const Component =
            typeof component === "string"
              ? Digit.ComponentRegistryService.getComponent(component)
              : component;

          return (
            <Route
              path={`${routeObj.route}`}
              key={index}
              element={
                <Component
                  config={{ texts, inputs, key, additionaFields }}
                  onSelect={handleSelect}
                  t={t}
                  formData={params}
                  renewApplication={application}
                  applicantData={params?.owner}
                  addressData={params?.address}
                  labels={labels}
                  disableFields={disableFields}
                />
              }
            />
          );
        })}

        <Route path="check/*" element={<CheckPage onSubmit={handleSubmit} value={params} renewApplication={application} />} />
        <Route path="acknowledgement/*" element={<GCAcknowledgement />} />
        <Route path="/*" element={<Navigate to={`${config.indexRoute}`} replace />} />
      </Routes>
    </div>
  );
};

export default GCEdit;
