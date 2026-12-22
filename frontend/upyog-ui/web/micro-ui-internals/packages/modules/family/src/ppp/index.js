/**
 * 
 * @description
 * FamilyCreate multi-step orchestrator component.
 * Dynamically resolves step routes defined in `createfamilyconfig.js`.
 * 
 * Capabilities:
 * - Manages session storage cache (`Family_Details`) mapped per `memberId`.
 * - Saves wizard progress to UPYOG Draft Service and restores saved form data at
 *   the first form step (Profile Details) when a draft is resumed.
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
import React, { useEffect, useRef, useState } from "react";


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
  const requestedDraftId = searchParams.get("draftId");
  const draftIdRef = useRef(requestedDraftId);
  const locallySavedDraftIdRef = useRef(null);
  const restoredDraftIdRef = useRef(null);
  const draftLookupPromiseRef = useRef(null);
  const draftLookupCompletedKeyRef = useRef(null);
  const draftSaveVersionRef = useRef(0);
  const draftSaveQueueRef = useRef(Promise.resolve());
  const isDraftEntryRoute =
    pathname.endsWith("/info") || pathname.endsWith("/profileDetails");
  const shouldDiscoverDraft =
    !requestedDraftId && !isJoinFlow && !isViewMode && isDraftEntryRoute;
  const [draftReady, setDraftReady] = useState(!requestedDraftId && !shouldDiscoverDraft);
  const [draftLoadError, setDraftLoadError] = useState("");
  const [draftSaveError, setDraftSaveError] = useState("");

  useEffect(() => {
    if (!requestedDraftId && draftIdRef.current) {
      const nextParams = new URLSearchParams(search);
      nextParams.set("draftId", draftIdRef.current);
      setDraftReady(true);
      navigate(`${pathname}?${nextParams.toString()}`, { replace: true });
      return undefined;
    }

    if (!requestedDraftId && !shouldDiscoverDraft) {
      setDraftReady(true);
      setDraftLoadError("");
      return undefined;
    }

    if (requestedDraftId && requestedDraftId === draftIdRef.current) {
      setDraftReady(true);
      setDraftLoadError("");
      return undefined;
    }

    if (requestedDraftId && requestedDraftId === locallySavedDraftIdRef.current) {
      draftIdRef.current = requestedDraftId;
      setDraftReady(true);
      return undefined;
    }
    if (requestedDraftId && requestedDraftId === restoredDraftIdRef.current) {
      setDraftReady(true);
      return undefined;
    }
    const lookupKey = requestedDraftId || "AUTO_CREATE_DRAFT";
    if (draftLookupCompletedKeyRef.current === lookupKey) return undefined;

    let active = true;
    setDraftReady(false);
    if (requestedDraftId) setDraftLoadError("");
    if (draftLookupPromiseRef.current?.key !== lookupKey) {
      draftLookupPromiseRef.current = {
        key: lookupKey,
        promise: (async () => {
          const limit = 100;
          let offset = 0;
          while (true) {
            const response = await Digit.FamilyService.searchDrafts({
              tenantId,
              businessService: "FAMILY_ID",
              moduleName: "family",
              status: "ACTIVE",
              offset,
              limit,
              sortBy: "lastModifiedTime",
              sortOrder: "DESC",
            });
            const drafts = Array.isArray(response?.items)
              ? response.items
              : Array.isArray(response?.Drafts)
                ? response.Drafts
                : [];
            const draft = requestedDraftId
              ? drafts.find((item) => (item?.draftId || item?.id) === requestedDraftId)
              : drafts.find((item) => item?.draftData?.flow === "CREATE");
            if (draft || !requestedDraftId || drafts.length < limit) return draft;
            offset += limit;
          }
        })(),
      };
    }

    draftLookupPromiseRef.current.promise.then((response) => {
      if (!active) return;
      const draft = response;
      if (!draft && !requestedDraftId) {
        draftLookupCompletedKeyRef.current = lookupKey;
        setDraftReady(true);
        return;
      }
      if (!draft?.draftData) throw new Error("Family ID draft was not found");

      const savedData = draft.draftData;
      const requestedFlow = searchParams.get("flow");
      const expectedFlow =
        requestedFlow === "join" || (!requestedFlow && isJoinFlow)
          ? "JOIN"
          : requestedFlow === "create"
            ? "CREATE"
            : null;
      if (expectedFlow && savedData.flow !== expectedFlow) {
        throw new Error(`Expected ${expectedFlow} flow but found ${savedData.flow}`);
      }
      const restoredDraftId = draft.draftId || draft.id;
      if (!restoredDraftId) throw new Error("Draft Service returned a Family ID draft without an identifier");
      draftIdRef.current = restoredDraftId;
      restoredDraftIdRef.current = restoredDraftId;
      setAllParams(savedData.familyDetails || {});
      setFamilyMembers(savedData.members || []);

      const currentJoinData = (() => {
        try {
          return JSON.parse(sessionStorage.getItem("Digit.family.joinData") || "null");
        } catch (error) {
          console.error("Unable to read verified Family ID join context:", error);
          return null;
        }
      })();
      if (savedData.flow === "JOIN" && !currentJoinData?.verifiedData) {
        sessionStorage.setItem("Digit.family.resumeDraft", JSON.stringify({ ...savedData, draftId: restoredDraftId }));
        navigate(`/upyog-ui/citizen/family/join-family?draftId=${encodeURIComponent(restoredDraftId)}`, { replace: true });
        return;
      }

      const nextParams = new URLSearchParams(search);
      nextParams.set("draftId", restoredDraftId);
      if (savedData.currentMemberId || loggedInUuid) nextParams.set("member", savedData.currentMemberId || loggedInUuid);
      draftLookupCompletedKeyRef.current = lookupKey;
      navigate(`profileDetails?${nextParams.toString()}`, { replace: true });
    }).catch((error) => {
      if (!active) return;
      console.error("Unable to restore Family ID draft:", error);
      draftLookupCompletedKeyRef.current = lookupKey;
      if (requestedDraftId) {
        setDraftLoadError("FAMILY_DRAFT_RESUME_FAILED");
      } else {
        setDraftSaveError("CS_SOMETHING_WENT_WRONG");
        setDraftReady(true);
      }
    });

    return () => {
      active = false;
    };
  }, [isDraftEntryRoute, isJoinFlow, isViewMode, loggedInUuid, navigate, requestedDraftId, search, setAllParams, shouldDiscoverDraft, tenantId]);

  useEffect(() => {
    if (!draftReady || isViewMode || !Object.keys(allParams || {}).length) return undefined;

    const savedJoinData = (() => {
      try {
        return JSON.parse(sessionStorage.getItem("Digit.family.joinData") || "null");
      } catch (error) {
        console.error("Unable to read Family ID join draft context:", error);
        return null;
      }
    })();
    const flow = isJoinFlow ? "JOIN" : "CREATE";
    const currentStep = pathname.split("/").pop();
    const draftData = {
      flow,
      currentStep,
      currentMemberId: memberId,
      familyDetails: allParams,
      members: getFamilyMembers(),
      familyId: savedJoinData?.familyId || savedJoinData?.verifiedData?.familyId || null,
    };

    const stripCredentials = (value) => {
      if (Array.isArray(value)) return value.map(stripCredentials);
      if (!value || typeof value !== "object") return value;
      return Object.fromEntries(
        Object.entries(value)
          .filter(([key]) => !/(otp|token|consent|reference|txn)/i.test(key))
          .map(([key, child]) => [key, stripCredentials(child)])
      );
    };

    const saveVersion = ++draftSaveVersionRef.current;
    const timeout = setTimeout(() => {
      draftSaveQueueRef.current = draftSaveQueueRef.current.then(async () => {
        if (saveVersion !== draftSaveVersionRef.current) return;
        try {
          const response = await Digit.FamilyService.saveDraft({
            draftId: draftIdRef.current || undefined,
            tenantId,
            businessService: "FAMILY_ID",
            moduleName: "family",
            draftData: stripCredentials(draftData),
          });
          const savedDraftId = response?.Draft?.draftId || response?.Draft?.id || response?.draft?.draftId;
          if (!savedDraftId) throw new Error("Draft Service returned no draft identifier");
          setDraftSaveError("");
          draftIdRef.current = savedDraftId;
          if (!searchParams.get("draftId")) {
            locallySavedDraftIdRef.current = savedDraftId;
            const nextParams = new URLSearchParams(search);
            nextParams.set("draftId", savedDraftId);
            navigate(`${pathname}?${nextParams.toString()}`, { replace: true });
          }
        } catch (error) {
          console.error("Unable to save Family ID draft:", error);
          setDraftSaveError("CS_SOMETHING_WENT_WRONG");
        }
      });
    }, 1000);

    return () => clearTimeout(timeout);
  }, [allParams, draftReady, isJoinFlow, isViewMode, memberId, navigate, pathname, search, searchParams, tenantId]);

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
    !requestedDraftId &&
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
  if (!draftReady) return <Loader />;
  if (draftLoadError) return <div role="alert">{t(draftLoadError)}</div>;

  commonFields = createfamilyconfig
    .filter((group) => !isJoinFlow || !group.body.some((step) => ["familyMembers", "selfAttested", "submitFamily"].includes(step.route)));
  commonFields.forEach((obj) => {
    config = config.concat(obj.body.filter((a) => !a.hideInCitizen));
  });

  config.indexRoute = "info";

  return (
    <React.Fragment>
    {draftSaveError && <div role="alert">{t(draftSaveError)}</div>}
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
