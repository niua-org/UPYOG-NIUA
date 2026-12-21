/**
 * 
 * @description
 * FamilyCreate multi-step orchestrator component.
 * Dynamically resolves step routes defined in `createfamilyconfig.js`.
 * 
 * Capabilities:
 * - Manages session storage cache (`Family_Details`) mapped per `memberId`.
 * - Handles forward and backward multi-step navigation via `goNext`.
 * - Supports two distinct business workflows:
 *   1. Create Family: Completes member details and review, then continues to the
 *      unified Preview step for member review, form preview/download, self-attested
 *      upload, and family submission.
 *   2. Join Family: Navigates to `FOUND_FAMILY` after the review step.
 * - Dynamically renders steps registered in `Digit.ComponentRegistryService`.
 * 
 * @param {Object} props
 * @param {string} [props.parentRoute] - Base parent route string.
 * @returns {React.ReactElement} Dynamic React Router Routes configuration.
 */

import { Loader } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import { useQueryClient } from "@tanstack/react-query";
import { Route, useLocation, useSearchParams, Routes, Navigate } from "react-router-dom";
import { createfamilyconfig } from "../config/createfamilyconfig";
import { PROFILE_ROUTES } from "../utils/constants";
import { stageVerifiedMember, getFamilyMembers, setFamilyMembers } from "../utils";
import { Timeline } from "@nudmcdgnpm/digit-ui-react-components";
import React from "react";


const FamilyCreate = ({ parentRoute }) => {
  const queryClient = useQueryClient();
  const { t } = useTranslation();
  const { pathname, search } = useLocation();
  const [searchParams] = useSearchParams();
  const navigate = Digit.Hooks.useCustomNavigate();
  let config = [];
  const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();

  const loggedInUuid = Digit.UserService.getUser()?.info?.uuid;
  const memberId = searchParams.get("member") || loggedInUuid;
  const isViewMode = searchParams.get("mode") === "view";
  const [allParams, setAllParams, clearParams] = Digit.Hooks.useSessionStorage("Family_Details", {});
  const params = allParams?.[memberId] || {};

  // Check if current flow is Join Family
  const isJoinFlow =
    searchParams.get("flow") === "join" ||
    (() => {
      try {
        const jd = JSON.parse(sessionStorage.getItem("Digit.family.joinData") || "null");
        return !!jd?.isJoinFlow;
      } catch {
        return false;
      }
    })();

  // Fetches common field configurations from MDMS
  ///TODO - Need to remove it later / add Profile Details
  let { data: commonFields, isLoading } = Digit.Hooks.useEnabledMDMS(Digit.ULBService.getStateId(), "PetService", [{ name: "CommonFieldsConfig" }],
    {
      select: (data) => {
        const formattedData = data?.["PetService"]?.["CommonFieldsConfigEmp"]
        return formattedData;
      },
    });



  const goNext = (skipStep, index, isAddMultiple, key) => {
    const currentPath = pathname.split("/").pop();
    const currentRoute = config.find((r) => r.route === currentPath) || config.find((r) => r.key === key);

    if (!currentRoute) {
      console.error(`[FamilyCreate] No config found for route "${currentPath}" or key "${key}".`);
      return;
    }

    let nextStep = isAddMultiple ? key : currentRoute.nextStep;

    const withMember = (to) => {
      if (to.startsWith("/")) return to;
      const params = new URLSearchParams(search);
      if (to === "previewDetails") params.delete("mode");
      const query = params.toString();
      return `${to}${query ? `?${query}` : ""}`;
    };
    const redirect = (to, state) =>
      navigate(withMember(to), skipStep ? { replace: true, ...(state != null && { state }) } : state != null ? { state } : undefined);

    // ── returnTo=checkPage: after editing a step, jump straight back ──────────
    const returnTo = searchParams.get("returnTo");
    if (returnTo === "checkPage" && nextStep !== null) {
      // Preserve ?member= and ?flow= when returning
      const params = new URLSearchParams(search);
      params.delete("returnTo");
      const suffix = params.toString() ? `?${params.toString()}` : "";
      return navigate(`checkPage${suffix}`);
    }

    if (
      !isJoinFlow &&
      !isViewMode &&
      currentRoute.route === "checkPage" &&
      nextStep === "previewDetails" &&
      memberId !== loggedInUuid
    ) {
      stageVerifiedMember(memberId, params.profileDetails?.relationshipWithHof);
    }

    // Final step completed
    if (nextStep === null) {
      if (isJoinFlow) {
        return navigate(PROFILE_ROUTES.FOUND_FAMILY);
      }

      if (!isViewMode) {
        const rel = params.profileDetails?.relationshipWithHof;
        const relCode = String(rel?.code || rel?.name || rel || "").toUpperCase().replace(/\s+/g, "_");
        if (memberId !== loggedInUuid) {
          stageVerifiedMember(memberId, rel);
        } else {
          const staged = getFamilyMembers();
          if (staged.some((m) => m.userUuid === memberId)) {
            setFamilyMembers(staged.map((m) => (m.userUuid === memberId ? { ...m, relationshipWithHead: relCode || m.relationshipWithHead || "SELF" } : m)));
          }
        }
      }
      return redirect(PROFILE_ROUTES.FAMILY_MEMBER_ADDED);
    }

    if (typeof nextStep !== "string") {
      console.error(`[FamilyCreate] Step "${currentRoute.route}" has invalid nextStep.`);
      return;
    }

    redirect(nextStep);
  };

  // Clears parameters on back navigation
  if (
    params &&
    Object.keys(params).length > 0 &&
    window.location.href.includes("/info") &&
    sessionStorage.getItem("docReqScreenByBack") !== "true"
  ) {
    clearParams();
    queryClient.invalidateQueries("Family_Details");
  };


  function handleSelect(key, data, skipStep, index, isAddMultiple = false) {
    if (!isViewMode) {
      setAllParams({ ...allParams, [memberId]: { ...params, [key]: { ...params[key], ...data } } });
    }
    goNext(skipStep, index, isAddMultiple, key);
  }

  function handleUpdate(key, data) {
    if (!isViewMode) {
      setAllParams({ ...allParams, [memberId]: { ...params, [key]: { ...params[key], ...data } } });
    }
  }

  const handleSkip = () => { };
  const handleMultiple = () => { };

  if (isLoading) {
    return <Loader />;
  }

  commonFields = createfamilyconfig
    .filter((group) => !isJoinFlow || !group.body.some((step) => ["familyMembers", "previewDetails", "selfAttested", "submitFamily"].includes(step.route)))
    .map((group) => isJoinFlow
      ? {
          ...group,
          body: group.body.map((step) => step.route === "checkPage" ? { ...step, nextStep: null } : step),
        }
      : group);
  commonFields.forEach((obj) => {
    config = config.concat(obj.body.filter((a) => !a.hideInCitizen));
  });

  config.indexRoute = "info";

  return (
    <React.Fragment>
    <Timeline config={config} />
    <Routes>
      {config.map((routeObj, index) => {
        const { component, texts, inputs, key } = routeObj;
        const Component = typeof component === "string" ? Digit.ComponentRegistryService.getComponent(component) : component;
        return (
          <Route
            path={`${routeObj.route}`}
            key={index}
            element={
              <Component config={{ texts, inputs, key, isViewMode, autoFetchProperties: routeObj.autoFetchProperties }} onSelect={handleSelect} onUpdate={handleUpdate} onSkip={handleSkip} t={t} formData={params} onAdd={handleMultiple} />
            }
          />
        );
      })}
      <Route path="*" element={<Navigate to={`${config.indexRoute}`} replace />} />
    </Routes>
    </React.Fragment>
  );
};

export default FamilyCreate;
