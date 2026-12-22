import React, { useState, useEffect, useMemo, useRef } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams, useLocation } from "react-router-dom";
import {
  Dropdown,
  FormStep,
  Loader,
  TextInput,
  Toast,
  DatePicker,
  MobileNumber
} from "@nudmcdgnpm/digit-ui-react-components";
import UploadDrawer from "../components/UploadDrawer";
import { FormField, AvatarUpload, toGenderOption, fetchThumbnail, useProfileUser, getVerifiedMember, getFamilyMembers, setFamilyMembers, formatMasterOptions } from "../utils";
import MandatoryFieldsNote from "../utils/MandatoryFieldsNote";
import { SPECIALLY_ABLED_YES } from "../utils/constants";
import { buildUpdateUserPayload, buildSessionUser, getBirthProofMetadata } from "../utils/payloads";
import { validators } from "../utils/profileValidators";
import DocumentUploadCard from "../utils/DocumentUploadCard";

/**
 * CreateProfile — Personal Details step of the Create Family / Join Family flow.
 * Collects the member profile, relationship, identity and supporting documents,
 * and specially-abled status. Certificate validity and disability percentage
 * are required and saved only when the specially-abled status is Temporary.
 * The Save & Next action shows the remaining mandatory-field count, and missing
 * required document uploads show a count-free reminder below the upload control.
 *
 * @param {Object} props
 * @param {Object} props.config - Wizard step configuration, including its data key.
 * @param {Function} props.onSelect - Saves the step and advances the wizard.
 * @param {Object} props.formData - Existing profile data used to initialize the form.
 * @returns {React.ReactElement} Personal Details form step.
 */


/**
 * Formats a date value as YYYY-MM-DD for the DatePicker component.
 */
const formatDateForInput = (dob) => {
  if (!dob) return "";
  if (typeof dob === "number") {
    const d = new Date(dob);
    if (!isNaN(d.getTime())) {
      return d.toISOString().split("T")[0];
    }
  }
  if (typeof dob === "string" && dob.includes("/")) {
    const parts = dob.split("/");
    if (parts.length === 3) {
      const [d, m, y] = parts;
      return `${y}-${m.padStart(2, "0")}-${d.padStart(2, "0")}`;
    }
  }
  return dob;
};

const getTomorrow = () => {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  return [
    date.getFullYear(),
    String(date.getMonth() + 1).padStart(2, "0"),
    String(date.getDate()).padStart(2, "0"),
  ].join("-");
};

const isFutureDate = (value) =>
  Boolean(value && /^\d{4}-\d{2}-\d{2}$/.test(value) && value >= getTomorrow());

const getDisabilityValidUntilError = (value) =>
  value && !isFutureDate(value) ? "PROFILE_DISABILITY_DATE_BACKDATE_NOT_ALLOWED" : null;

const normalizeDivyangStatus = (value) => {
  if (!value) return null;
  const code = typeof value === "object" ? value.code || value.name : value;
  return {
    ...(typeof value === "object" ? value : {}),
    code: String(code).toUpperCase(),
    name: typeof value === "object" ? value.name || code : code,
  };
};

/**
 * Normalizes gender value from user profile to standard Dropdown shape with display name
 */
const normalizeGender = (gender) => {
  if (!gender) return null;
  const rawCode = typeof gender === "object" ? (gender.code || gender.value || gender.name) : gender;
  if (!rawCode) return null;
  const code = String(rawCode).toUpperCase();
  const name = code.charAt(0) + code.slice(1).toLowerCase();
  return {
    i18nKey: `PT_COMMON_GENDER_${code}`,
    code,
    value: code,
    name,
  };
};

// Dropdown options for Yes/No fields
const YES_NO_OPTIONS = [
  { code: "YES", name: "Yes" },
  { code: "NO", name: "No" },
];

const VOTER_ID_VERIFY_URL = "/requester-services-dx/voterid/v1/_verify";

const getVoterIdVerificationError = (response, t) =>
  response?.Errors?.[0]?.message ||
  response?.Errors?.[0]?.description ||
  (response?.isVerified === false || response?.isValid === false || response?.valid === false
    ? response?.message || t("CORE_COMMON_ERROR")
    : null) ||
  (response?.responseInfo?.status && response.responseInfo.status !== "SUCCESS"
    ? response.responseInfo.message || t("CORE_COMMON_ERROR")
    : null);

// Dropdown options for Birth Location (Urban / Rural)
const getSelectedOption = (value, options = []) => {
  if (!value || !Array.isArray(options)) return null;

  const selectedValue =
    typeof value === "object"
      ? value.code || value.name
      : value;

  return (
    options.find(
      (option) =>
        option.code === selectedValue ||
        option.name === selectedValue
    ) || null
  );
};

const isHeadOfFamilyRelationship = (relationship) => {
  const code = String(relationship?.code || relationship?.name || relationship || "")
    .toUpperCase()
    .replace(/[\s-]+/g, "_");
  return code === "HOF";
};

// calculate age from date of birth
const getAge = (dob) => {
  if (!dob) return "";
  const birthDate = new Date(dob);
  if (Number.isNaN(birthDate.getTime())) return "";
  const today = new Date();
  let age = today.getFullYear() - birthDate.getFullYear();
  if (
    today.getMonth() < birthDate.getMonth() ||
    (today.getMonth() === birthDate.getMonth() && today.getDate() < birthDate.getDate())
  ) {
    age -= 1;
  }
  return age >= 0 ? String(age) : "";
};

const CreateProfile = ({ config, onSelect, formData }) => {
  const { t } = useTranslation();
  const stateId = Digit.ULBService.getStateId() || Digit.ULBService.getCurrentTenantId();
  const { user: loggedInUser, loading } = useProfileUser();
  const saved = formData?.[config?.key] || {};
  const { data: allCities = [], isLoading: isLoadingCities } = Digit.Hooks.useTenants();

  // `?member=<uuid>` = a member added through Aadhaar; no param (or own uuid) = the applicant themself.
  // Everything below prefills from `user`: the logged-in user's profile, or the Aadhaar-verified details of the member.
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const memberParam = searchParams.get("member");
  const isViewMode = searchParams.get("mode") === "view" || !!config?.isViewMode;
  const isSelf = !memberParam || memberParam === Digit.UserService.getUser()?.info?.uuid;
  const isJoinFlow = searchParams.get("flow") === "join";
  const isInitialFamilyHead = isSelf && !isJoinFlow;
  const routerVerifiedMember = location?.state?.verifiedMember;

  /**
   * Fetch all "Family" MDMS dropdown masters in a single request.
   * Note: `useEnabledMDMS` resolves asynchronously, so destructured lists default to `[]`
   * to keep dropdowns and effects safe before the API responds.
   */
  const { data: familyMdms = {} } = Digit.Hooks.useEnabledMDMS(
    stateId,
    "Family",
    [
      { name: "Relationship" },
      { name: "BirthDocument" },
      { name: "IdentityProof" },
      { name: "ProfileCast" },
      { name: "CasteDocument" },
      { name: "DisabilityDocument" },
      { name: "DisabilityType" }, 
      { name: "CertificateIssuer" },
      { name: "Village" },
      { name: "RegistrationOfficerDesignation" },
      { name: "LocalityType" },
      { name: "Occupation" },
      { name: "Districts" }
    ],
    {
      select: (data) => {
        const family = data?.["Family"] || {};
        return {
          relationshipData: formatMasterOptions(family.Relationship),
          birthDocument: formatMasterOptions(family.BirthDocument),
          identityProof: formatMasterOptions(family.IdentityProof),
          CASTE_CATEGORY_OPTIONS: formatMasterOptions(family.ProfileCast),
          casteDocumentOptions: formatMasterOptions(family.CasteDocument),
          disabilityDocumentOptions: formatMasterOptions(family.DisabilityDocument),
          disabilityTypeOptions: formatMasterOptions(family.DisabilityType),
          certificateIssuerOptions: formatMasterOptions(family.CertificateIssuer),
          villageOptions: formatMasterOptions(family.Village),
          registrationOfficerDesignationOptions: formatMasterOptions(family.RegistrationOfficerDesignation),
          localityTypeOptions: formatMasterOptions(family.LocalityType),
          occupationData: formatMasterOptions(family.Occupation),
          districtOptions: formatMasterOptions(family.Districts)
        };
      },
    }
  );

  const {
    relationshipData = [],
    birthDocument = [],
    identityProof = [],
    casteDocumentOptions = [],
    disabilityDocumentOptions = [],
    CASTE_CATEGORY_OPTIONS = [],
    disabilityTypeOptions = [], 
    certificateIssuerOptions = [],
    villageOptions = [],
    registrationOfficerDesignationOptions = [],
    localityTypeOptions = [],
    occupationData = [],
    districtOptions = []
  } = familyMdms;


  const occupationOptions = occupationData.map((occupation) => ({
    i18nKey: `PROFILE_OCCUPATION_${occupation.code}`,
    code: `${occupation.code}`,
    value: `${occupation.name}`,
  }));

  const user = useMemo(() => {
    if (isSelf) return loggedInUser;
    // Prefer member passed in router navigation state (in-memory, keeps Aadhaar mobile locked and avoids sessionStorage persistence);
    // fall back to getVerifiedMember() from sessionStorage if navigating back or refreshing.
    const routerMatch =
      routerVerifiedMember?.userUuid === memberParam || routerVerifiedMember?.uuid === memberParam;
    const verified = routerMatch ? routerVerifiedMember : getVerifiedMember();
    if (!verified || (verified.userUuid !== memberParam && verified.uuid !== memberParam)) {
      return {};
    }
    const gender = verified.gender || verified.demographics?.gender;
    const mob = routerMatch
      ? routerVerifiedMember.mobileNumber || routerVerifiedMember.demographics?.mobileNumber
      : verified.mobileNumber || verified.demographics?.mobileNumber;
    return {
      userUuid: verified.userUuid || verified.uuid,
      name: verified.demographics?.name || verified.name || "",
      dob: verified.demographics?.dob || verified.dob || "",
      // Strictly accept only valid 10-digit mobile numbers; masked strings (e.g. XXXXXX1234) fallback to ""
      mobileNumber: /^\d{10}$/.test(String(mob || "")) ? String(mob) : "",
      gender: String(gender || "").length === 1 ? { M: "MALE", F: "FEMALE", T: "TRANSGENDER" }[String(gender).toUpperCase()] : gender,
    };
  }, [isSelf, memberParam, loggedInUser, routerVerifiedMember]);

  // Profile Avatar State
  const [photoId, setPhotoId] = useState(saved.photo || user?.photo || "");
  const [photoThumb, setPhotoThumb] = useState(null);
  const [showUploadDrawer, setShowUploadDrawer] = useState(false);

  // Form Fields State
  const [form, setForm] = useState({
    name: saved.name || user?.name || "",
    gender: saved.gender || normalizeGender(user?.gender) || toGenderOption(user?.gender),
    dob: saved.dob || formatDateForInput(user?.dob) || "",
    mobileNumber: saved.mobileNumber || user?.mobileNumber || "",
    altContactNumber: saved.altContactNumber || user?.altContactNumber || "",
    emailId: saved.emailId || user?.emailId || "",
    firstName: saved.firstName || (saved.name || user?.name || "").trim().split(/\s+/)[0] || "",
    lastName: saved.lastName || (saved.name || user?.name || "").trim().split(/\s+/).slice(1).join(" ") || "",
    birthLocation: getSelectedOption(saved.birthLocation, localityTypeOptions),
    birthCity: saved.birthCity || null,
    birthLocality: saved.birthLocality || saved.birthBlockTown || null,
    birthVillage: getSelectedOption(saved.birthVillage, villageOptions),
    registrationOfficerDesignation: getSelectedOption(saved.registrationOfficerDesignation, registrationOfficerDesignationOptions),
    disabilityType: saved.disabilityType || null,
    disabilityPercentage: saved.disabilityPercentage ?? "",
    divyangStatus: normalizeDivyangStatus(saved.divyangStatus),
    disabilityIssuer: saved.disabilityIssuer || "",
    disabilityValidUntil: saved.disabilityValidUntil || "",
    voterEnrolled: saved.voterEnrolled || null,
    voterIdNumber: saved.voterIdNumber || "",
    voterEro: saved.voterEro || "",
    birthProofMetadata: getBirthProofMetadata(saved.birthProofMetadata),
    guardianName: saved.guardianName || user?.guardianName || "",
  });

  // Additional Dropdown Fields
  // Note: `caste` and `speciallyAbled` start as `null` (when not in `saved`) because their options
  // load asynchronously from MDMS; indexing `options[0]`/`options[1]` during initial render would throw.
  const [relationshipWithHof, setRelationshipWithHof] = useState(saved.relationshipWithHof || null);
  const [occupation, setOccupation] = useState(getSelectedOption(saved.occupation, occupationOptions));
  const [caste, setCaste] = useState(getSelectedOption(saved.caste, CASTE_CATEGORY_OPTIONS));
  const [district, setDistrict] = useState(saved.birthDistrict || null);

  const headRelationshipOption = relationshipData.find(isHeadOfFamilyRelationship);
  const selectableRelationshipData = isInitialFamilyHead
    ? headRelationshipOption
      ? [headRelationshipOption]
      : []
    : relationshipData.filter((relationship) => !isHeadOfFamilyRelationship(relationship));

  useEffect(() => {
    if (isInitialFamilyHead && headRelationshipOption) {
      const selectedCode = String(relationshipWithHof?.code || relationshipWithHof?.name || relationshipWithHof || "")
        .toUpperCase()
        .replace(/[\s-]+/g, "_");
      const headCode = String(headRelationshipOption.code || headRelationshipOption.name || "")
        .toUpperCase()
        .replace(/[\s-]+/g, "_");
      if (selectedCode !== headCode) {
        setRelationshipWithHof(headRelationshipOption);
      }
    } else if (!isInitialFamilyHead && isHeadOfFamilyRelationship(relationshipWithHof)) {
      setRelationshipWithHof(null);
    }
  }, [isInitialFamilyHead, headRelationshipOption, relationshipWithHof]);

  const [speciallyAbled, setSpeciallyAbled] = useState(saved.speciallyAbled || null);
  const divyangStatusOptions = [
    { code: "PERMANENT", name: t("PERMANENT") },
    { code: "TEMPORARY", name: t("TEMPORARY") },
  ];
  const isTemporaryDivyang = form.divyangStatus?.code === "TEMPORARY";
  // Prefill Birth Location after LocalityType MDMS options are loaded
  useEffect(() => {
    if (!saved.birthLocation || !localityTypeOptions.length) return;

    setForm((prev) => {
      if (prev.birthLocation) return prev;
      return {
        ...prev,
        birthLocation: getSelectedOption(
          saved.birthLocation,
          localityTypeOptions
        ),
      };
    });
  }, [saved.birthLocation, localityTypeOptions]);

    useEffect(() => {
    if (!saved.caste || !CASTE_CATEGORY_OPTIONS.length) return;

    setCaste((prev) => {
      if (prev) return prev;
      return getSelectedOption(saved.caste, CASTE_CATEGORY_OPTIONS);
    });
  }, [saved.caste, CASTE_CATEGORY_OPTIONS]);

  useEffect(() => {
    if (!saved.birthVillage || !villageOptions.length) return;
    setForm((prev) => {
      if (prev.birthVillage) return prev;
      return { ...prev, birthVillage: getSelectedOption(saved.birthVillage, villageOptions) };
    });
  }, [saved.birthVillage, villageOptions]);


  // Speacially able dropdown options
  const speciallyAbledOptions = [
    { 
      name: t("YES"), 
      code: "Yes" ,
      i18nKey: "Yes"
    }, 
    { 
      name: t("NO"), 
      code: "No" ,
      i18nKey: "No"
    }
  ]

  // Document Proofs State
  const [identityProofType, setIdentityProofType] = useState(saved.identityProofType || null);
  const [identityProofFile, setIdentityProofFile] = useState(saved.identityProofFile || null);

  const [birthProofType, setBirthProofType] = useState(saved.birthProofType || null);
  const [birthProofFile, setBirthProofFile] = useState(saved.birthProofFile || null);

  const [casteProofType, setCasteProofType] = useState(saved.casteProofType || null);
  const [casteProofFile, setCasteProofFile] = useState(saved.casteProofFile || saved.casteProof || null);

  const [disabilityProofType, setDisabilityProofType] = useState(saved.disabilityProofType || null);
  const [disabilityProofFile, setDisabilityProofFile] = useState(saved.disabilityProofFile || saved.disabilityProof || null);
  const voterProofType = saved.voterProofType || { code: "VOTER_ID", name: "Voter ID Proof" };
  const [voterProofFile, setVoterProofFile] = useState(saved.voterProofFile || null);

  const [errors, setErrors] = useState({});
  const [toast, setToast] = useState(null);
  const [saving, setSaving] = useState(false);
  const [voterIdValidation, setVoterIdValidation] = useState({ value: "", status: "idle" });
  const voterIdValidationRequest = useRef(0);

  //helper to show toast
  const showToast = (error, label) => setToast({ error, label, id: Date.now() });

  // Fetch thumbnail for initial photo
  useEffect(() => {
    const existingPhoto = saved.photo || user?.photo;
    if (existingPhoto) {
      setPhotoId(existingPhoto);
      fetchThumbnail(existingPhoto, stateId).then(setPhotoThumb);
    }
  }, [user?.photo, saved.photo]);

  // Sync loaded user info
  useEffect(() => {
    if (user && (user.name || user.dob || user.gender || user.mobileNumber)) {
      setForm((prev) => ({
        ...prev,
        name: !isSelf ? (user.name || prev.name || "") : (prev.name || user.name || ""),
        gender: !isSelf
          ? (normalizeGender(user.gender) || toGenderOption(user.gender) || prev.gender)
          : (prev.gender || normalizeGender(user.gender) || toGenderOption(user.gender)),
        dob: !isSelf
          ? (formatDateForInput(user.dob) || prev.dob || "")
          : (prev.dob || formatDateForInput(user.dob) || ""),
        mobileNumber: !isSelf
          ? (user.mobileNumber || prev.mobileNumber || "")
          : (prev.mobileNumber || user.mobileNumber || ""),
        altContactNumber: prev.altContactNumber || user.altContactNumber || "",
        emailId: prev.emailId || user.emailId || "",
        firstName: prev.firstName || (user.name || "").trim().split(/\s+/)[0] || "",
        lastName: prev.lastName || (user.name || "").trim().split(/\s+/).slice(1).join(" ") || "",
        guardianName: prev.guardianName || user.guardianName || "",
      }));
    }
  }, [user, isSelf]);

  // Gender options hook
  const { data: genderData } = Digit.Hooks.pt.useGenderMDMS(stateId, "common-masters", "GenderType");
  const genderOptions = useMemo(() => {
    if (genderData && genderData.length > 0) {
      return genderData.map((g) => {
        const opt = toGenderOption(g.code) || { i18nKey: `PT_COMMON_GENDER_${g.code}`, code: g.code, value: g.code };
        return {
          ...opt,
          name: g.code.charAt(0).toUpperCase() + g.code.slice(1).toLowerCase(),
        };
      });
    }
  
  }, [genderData]);

  // Derived state for conditional proofs
  const isSpeciallyAbled = speciallyAbled?.code === "Yes" || speciallyAbled?.code === SPECIALLY_ABLED_YES;
  const isGeneralCaste = ["GENERAL", "GEN"].includes(String(caste?.code || caste?.name || "").toUpperCase());
  const needsCasteProof = caste && !isGeneralCaste;
  const isRuralBirth = String(form.birthLocation?.code || "").toUpperCase() === "RURAL";
  const isVoterEnrolled = form.voterEnrolled?.code === "YES";
  const birthProofCode = [birthProofType?.code, birthProofType?.name].filter(Boolean).join(" ").toUpperCase();
  const isBirthCertificate = birthProofCode.includes("BIRTH");
  const isMatricProof = birthProofCode.includes("MATRIC");
  const isSchoolProof = birthProofCode.includes("SCHOOL");
  const isPassportProof = birthProofCode.includes("PASSPORT");
  const isElectoralProof = birthProofCode.includes("ELECTORAL") || birthProofCode.includes("VOTER");

  useEffect(() => {
    const value = (form.voterIdNumber || "").trim();
    const requestId = ++voterIdValidationRequest.current;

    if (isViewMode || !isVoterEnrolled || !value) {
      setVoterIdValidation({ value, status: "idle" });
      if (!isVoterEnrolled || !value) {
        setErrors((prev) => ({ ...prev, voterIdNumber: null }));
      }
      return () => {
        if (voterIdValidationRequest.current === requestId) voterIdValidationRequest.current += 1;
      };
    }

    const formatError = validators.voterIdNumber(value);
    if (formatError) {
      setVoterIdValidation({ value, status: "invalid" });
      setErrors((prev) => ({ ...prev, voterIdNumber: formatError }));
      return () => {
        if (voterIdValidationRequest.current === requestId) voterIdValidationRequest.current += 1;
      };
    }

    setVoterIdValidation({ value, status: "pending" });
    const timeoutId = setTimeout(async () => {
      try {
        const response = await Digit.CustomService.getResponse({
          url: VOTER_ID_VERIFY_URL,
          data: { epicNumber: value },
        });
        if (voterIdValidationRequest.current !== requestId) return;

        const verificationError = getVoterIdVerificationError(response, t);
        setVoterIdValidation({ value, status: verificationError ? "invalid" : "valid" });
        setErrors((prev) => ({ ...prev, voterIdNumber: verificationError || null }));
      } catch (err) {
        if (voterIdValidationRequest.current !== requestId) return;
        console.error("Voter ID verification error:", err);
        const errorMessage =
          err?.response?.data?.Errors?.[0]?.message ||
          err?.response?.data?.Errors?.[0]?.description ||
          err?.Errors?.[0]?.message ||
          err?.Errors?.[0]?.description ||
          t("CORE_COMMON_ERROR");
        setVoterIdValidation({ value, status: "invalid" });
        setErrors((prev) => ({ ...prev, voterIdNumber: errorMessage }));
      }
    }, 400);

    return () => {
      clearTimeout(timeoutId);
      if (voterIdValidationRequest.current === requestId) voterIdValidationRequest.current += 1;
    };
  }, [form.voterIdNumber, isVoterEnrolled, isViewMode, t]);

  const { data: fetchedLocalities = [], isLoading: isLoadingLocalities } = Digit.Hooks.useBoundaryLocalities(
    form.birthCity?.code || form.birthCity,
    "revenue",
    { enabled: !!form.birthCity },
    t
  );
  const birthLocalityOptions = useMemo(
    () =>
      fetchedLocalities.map((locality) => ({
        i18nKey: locality.i18nkey,
        code: locality.code,
        label: locality.label,
        area: locality.area,
        boundaryNum: locality.boundaryNum,
      })),
    [fetchedLocalities]
  );

  const filteredCities = useMemo(() => {
    if (!district) return allCities;
    return allCities.filter((city) => city?.city?.districtCode === district.code);
  }, [allCities, district]);


  const selectedBirthCity = filteredCities.find((city) => city.code === (form.birthCity?.code || form.birthCity)) || form.birthCity;
  const selectedBirthLocality =birthLocalityOptions.find((locality) => locality.code === (form.birthLocality?.code || form.birthLocality)) || form.birthLocality;

  const setDropdownValue = (field, value) => {
    setFieldValue(field, value);
  };

  useEffect(() => {
    if (!occupationOptions.length) return;
    setOccupation((current) => getSelectedOption(current || saved.occupation, occupationOptions));
  }, [occupationData, saved.occupation]);

  const setFieldValue = (field, valueOrEvent) => {
    const value = valueOrEvent && valueOrEvent.target !== undefined ? valueOrEvent.target.value : valueOrEvent;
    setForm((prev) => ({ ...prev, [field]: value }));
    setErrors((prev) => ({ ...prev, [field]: null }));
  };

  const setBirthProofMetadata = (field, value) => {
    setForm((prev) => {
      const birthProofMetadata = getBirthProofMetadata(prev.birthProofMetadata);
      if (field === "registeredFromState") delete birthProofMetadata.registrationOfficer;
      return {
        ...prev,
        birthProofMetadata: { ...birthProofMetadata, [field]: value },
      };
    });
    setErrors((prev) => ({ ...prev, [`birthProofMetadata.${field}`]: null }));
  };

  const handleCasteChange = (val) => {
    setCaste(val);
    setErrors((prev) => ({ ...prev, caste: null }));
    if (["GENERAL", "GEN"].includes(String(val?.code || val?.name || "").toUpperCase())) {
      setCasteProofFile(null);
      setCasteProofType(null);
      setErrors((prev) => ({ ...prev, casteProofFile: null }));
    }
  };

  const handleSpeciallyAbledChange = (val) => {
    setSpeciallyAbled(val);
    setErrors((prev) => ({ ...prev, speciallyAbled: null }));
    if (val?.code === "No") {
      setFieldValue("divyangStatus", null);
      setFieldValue("disabilityPercentage", "");
      setDisabilityProofFile(null);
      setDisabilityProofType(null);
      setErrors((prev) => ({ ...prev, disabilityProofFile: null }));
    }
  };

  // Profile photo upload callbacks
  const handlePhotoUploaded = async (fileStoreId) => {
    setPhotoId(fileStoreId);
    const thumb = fileStoreId ? await fetchThumbnail(fileStoreId, stateId) : null;
    setPhotoThumb(thumb);
    setShowUploadDrawer(false);
    if (fileStoreId) {
      setErrors((prev) => {
        const next = { ...prev };
        delete next.photo;
        return next;
      });
    }
    showToast(false, t("PROFILE_PHOTO_UPLOAD_SUCCESS"));
  };

  const removeProfilePic = () => {
    setPhotoId(null);
    setPhotoThumb(null);
    setShowUploadDrawer(false);
    setErrors((prev) => ({
      ...prev,
      photo: "CORE_COMMON_PROFILE_PHOTO_REQUIRED",
    }));
    showToast(false, t("PROFILE_PHOTO_REMOVED"));
  };

  // Collects every validation error for the current values (pure: does not touch state)
  const isVoterIdVerified =
    !isVoterEnrolled ||
    (voterIdValidation.status === "valid" && voterIdValidation.value === form.voterIdNumber.trim());

  const collectErrors = () => {
    const nextErrors = {};

    // Profile photo validation (mandatory)
    if (!photoId) {
      nextErrors.photo = "CORE_COMMON_PROFILE_PHOTO_REQUIRED";
    }

    if (!form.firstName?.trim()) nextErrors.firstName = "CORE_COMMON_PROFILE_NAME_REQUIRED";
    if (!form.gender) nextErrors.gender = "CORE_COMMON_PROFILE_GENDER_REQUIRED";
    if (!form.dob) nextErrors.dob = "CORE_COMMON_PROFILE_DOB_REQUIRED";
    if (!getAge(form.dob)) nextErrors.age = "CORE_COMMON_PROFILE_DOB_REQUIRED";
    if (!form.mobileNumber?.trim()) nextErrors.mobileNumber = "CORE_COMMON_PROFILE_MOBILE_REQUIRED";
    if (!form.emailId?.trim()) nextErrors.emailId = "CORE_COMMON_PROFILE_EMAIL_REQUIRED";

    // Validate 10-digit format only if user entered an alternate number (since it is optional)
    if (form.altContactNumber?.trim() && validators.altMobileNumber(form.altContactNumber)) {
      nextErrors.altContactNumber = validators.altMobileNumber(form.altContactNumber);
    }
    if (form.emailId && validators.email(form.emailId)) {
      nextErrors.emailId = validators.email(form.emailId);
    }

    if (!caste) nextErrors.caste = "PROFILE_CASTE_REQUIRED";
    if (!speciallyAbled) nextErrors.speciallyAbled = "PROFILE_SPECIALLY_ABLED_REQUIRED";

    // Relationship with Head of Family is mandatory
    if (!relationshipWithHof) nextErrors.relationshipWithHof = "ERR_SELECT_RELATIONSHIP";

    // Identity Proof validation
    if (!identityProofType) nextErrors.identityProofType = "PROFILE_SELECT_DOC_TYPE";
    if (!identityProofFile?.fileStoreId) nextErrors.identityProofFile = "PROFILE_PROOF_REQUIRED";

    // DOB Proof validation
    if (!birthProofType) nextErrors.birthProofType = "PROFILE_SELECT_DOC_TYPE";
    if (!birthProofFile?.fileStoreId) nextErrors.birthProofFile = "PROFILE_PROOF_REQUIRED";

    // Caste Certificate validation (when caste !== General)
    if (needsCasteProof && !casteProofFile?.fileStoreId) {
      nextErrors.casteProofFile = "PROFILE_PROOF_REQUIRED";
    }

    // Disability Proof validation (when specially abled === Yes)
    if (isSpeciallyAbled && !disabilityProofFile?.fileStoreId) {
      nextErrors.disabilityProofFile = "PROFILE_PROOF_REQUIRED";
    }

    if (!form.birthLocation) nextErrors.birthLocation = "PROFILE_BIRTH_LOCATION_REQUIRED";
    if (form.birthLocation) {
      if (form.birthLocation && !district) nextErrors.birthDistrict = "PROFILE_DISTRICT_REQUIRED";
      if (!form.birthCity) nextErrors.birthCity = "PROFILE_BIRTH_CITY_REQUIRED";
      if (!form.birthLocality) nextErrors.birthLocality = "PROFILE_BIRTH_LOCALITY_REQUIRED";
      if (isRuralBirth && !form.birthVillage) nextErrors.birthVillage = "PROFILE_BIRTH_VILLAGE_REQUIRED";
    }
    if (!form.voterEnrolled) nextErrors.voterEnrolled = "PROFILE_VOTER_ENROLMENT_REQUIRED";
    if (!occupation) nextErrors.occupation = "PROFILE_FIELD_REQUIRED";

    if (isVoterEnrolled) {
      if (!form.voterIdNumber?.trim()) nextErrors.voterIdNumber = "PROFILE_VOTER_ID_REQUIRED";
      else {
        const voterIdError = validators.voterIdNumber(form.voterIdNumber);
        if (voterIdError) nextErrors.voterIdNumber = voterIdError;
        else if (
          voterIdValidation.status === "invalid" &&
          voterIdValidation.value === form.voterIdNumber.trim()
        ) {
          nextErrors.voterIdNumber = errors.voterIdNumber || "CORE_COMMON_ERROR";
        }
      }
      if (!form.voterEro?.trim()) nextErrors.voterEro = "PROFILE_VOTER_ERO_REQUIRED";
      if (!voterProofFile?.fileStoreId) nextErrors.voterProofFile = "PROFILE_PROOF_REQUIRED";
    }

    if (isSpeciallyAbled) {
      if (!form.divyangStatus) nextErrors.divyangStatus = "PROFILE_FIELD_REQUIRED";
      if (!form.disabilityType) nextErrors.disabilityType = "PROFILE_DISABILITY_TYPE_REQUIRED";
      if (isTemporaryDivyang && (form.disabilityPercentage === "" || Number(form.disabilityPercentage) < 0 || Number(form.disabilityPercentage) > 100)) {
        nextErrors.disabilityPercentage = "PROFILE_DISABILITY_PERCENTAGE_REQUIRED";
      }
      if (!form.disabilityIssuer) nextErrors.disabilityIssuer = "PROFILE_DISABILITY_ISSUER_REQUIRED";
      if (isTemporaryDivyang && !form.disabilityValidUntil) {
        nextErrors.disabilityValidUntil = "PROFILE_DISABILITY_VALIDITY_REQUIRED";
      } else if (isTemporaryDivyang && getDisabilityValidUntilError(form.disabilityValidUntil)) {
        nextErrors.disabilityValidUntil = getDisabilityValidUntilError(form.disabilityValidUntil);
      }
      if (!disabilityProofType) nextErrors.disabilityProofType = "PROFILE_SELECT_DOC_TYPE";
    }
    if (needsCasteProof && !casteProofType) nextErrors.casteProofType = "PROFILE_SELECT_DOC_TYPE";

    const requiredBirthMetadata = isBirthCertificate
      ? ["registrationDate", "registrationNumber", "registeredFromState"]
      : isMatricProof
        ? ["issueDate", "certificateNumber", "board"]
        : isSchoolProof
          ? ["issueDate", "board", "schoolName", "schoolState"]
          : isPassportProof
            ? ["issueDate", "expiryDate", "placeOfIssue", "passportNumber"]
            : isElectoralProof
              ? ["issueDate", "electoralOfficer"]
              : [];
    if (isBirthCertificate && form.birthProofMetadata?.registeredFromState?.code === "YES") {
      requiredBirthMetadata.push("registrationOfficer");
    }
    requiredBirthMetadata.forEach((field) => {
      if (!form.birthProofMetadata?.[field]) {
        nextErrors[`birthProofMetadata.${field}`] = "PROFILE_FIELD_REQUIRED";
      }
    });

    return nextErrors;
  };

  // Save & Next stays disabled until every mandatory field / document is filled and valid
  const isFormComplete = Object.keys(collectErrors()).length === 0 && isVoterIdVerified;
  const mandatoryFieldsRemaining = Object.keys(collectErrors()).length + (isVoterIdVerified ? 0 : 1);

  // Validation on submit: shows the inline errors
  const validateForm = () => {
    const nextErrors = collectErrors();
    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  // Compile full form payload
  const compilePayload = () => ({
    ...form,
    name: [form.firstName, form.lastName].filter(Boolean).join(" ") || form.name,
    photo: photoId,
    relationshipWithHof,
    occupation,
    caste,
    divyangStatus: isSpeciallyAbled ? form.divyangStatus : null,
    disabilityPercentage: isSpeciallyAbled && isTemporaryDivyang ? form.disabilityPercentage : "",
    disabilityValidUntil: isSpeciallyAbled && isTemporaryDivyang ? form.disabilityValidUntil : "",
    casteProof: needsCasteProof ? casteProofFile : null,
    casteProofType,
    speciallyAbled,
    disabilityProof: isSpeciallyAbled ? disabilityProofFile : null,
    disabilityProofType,
    voterProofType: isVoterEnrolled ? voterProofType : null,
    voterProofFile: isVoterEnrolled ? voterProofFile : null,
    identityProofType,
    identityProofFile,
    birthProofType,
    birthProofFile,
    birthDistrict: district
  });

  // Save & Next (or Next in view mode)
  const handleNext = async () => {
    if (saving) return;

    if (isViewMode) {
      onSelect(config.key, compilePayload());
      return;
    }

    if (!validateForm() || !isVoterIdVerified) {
      showToast(true, t("PLEASE_FILL_MANDATORY_FIELDS"));
      return;
    }

    // Only the applicant's own profile is updated; another member's details are kept in the flow data only
    if (isSelf) {
      setSaving(true);
      try {
        const userInfo = Digit.UserService.getUser()?.info || {};
        const payload = buildUpdateUserPayload({
          userInfo,
          form: {
            ...form,
            gender: form.gender?.value || form.gender?.code || form.gender,
          },
          photoId: photoId || user?.photo || "",
          locale: Digit.StoreData.getCurrentLanguage(),
        });

        const res = await Digit.UserService.updateUser(payload, stateId);
        if (res?.responseInfo?.status === "SUCCESS" || res?.user) {
          const sessionUser = Digit.UserService.getUser();
          if (sessionUser) {
            Digit.UserService.setUser(buildSessionUser({ sessionUser, form, photoThumb }));
          }
        } else {
          throw new Error(res?.Errors?.[0]?.message || res?.Errors?.[0]?.description || "FAILED_TO_UPDATE_PROFILE");
        }
      } catch (err) {
        console.error("User update error:", err);
        const errorMessage =
          err?.response?.data?.Errors?.[0]?.message ||
          err?.response?.data?.Errors?.[0]?.description ||
          err?.Errors?.[0]?.message ||
          err?.Errors?.[0]?.description ||
          t("CORE_COMMON_PROFILE_UPDATE_ERROR");
        showToast(true, errorMessage);
        setSaving(false);
        return; // Stop the flow; do not advance to the next step when save fails
      } finally {
        setSaving(false);
      }

      // Sync applicant relationship directly into staged family members list
      try {
        const relCode = String(relationshipWithHof?.code || relationshipWithHof?.name || relationshipWithHof || "").toUpperCase();
        if (relCode) {
          const staged = getFamilyMembers();
          if (staged && staged.length > 0 && staged.some((m) => m.userUuid === user?.uuid)) {
            setFamilyMembers(staged.map((m) => (m.userUuid === user?.uuid ? { ...m, relationshipWithHead: relCode } : m)));
          }
        }
      } catch (err) {
        console.warn("Failed to sync applicant relationship to family members list", err);
      }
    }

    onSelect(config.key, compilePayload());
  };

  if (loading) return <Loader />;

  return (
    <React.Fragment>
      <FormStep
        config={{
          ...config,
          texts: {
            ...config?.texts,
            header: config?.texts?.header || "ES_TITLE_PROFILE_DETAILS",
            submitBarLabel: isViewMode ? "COMMON_NEXT" : (config?.texts?.submitBarLabel || "COMMON_SAVE_NEXT"),
          },
        }}
        onSelect={handleNext}
        isDisabled={isViewMode ? false : (saving || !isFormComplete)}
        submitBarNote={<MandatoryFieldsNote remaining={mandatoryFieldsRemaining} t={t} />}
        t={t}
      >
        {/* Profile Avatar / Photo Upload Card */}
        <div
          className={`create-profile-photo-card ${errors.photo ? "create-profile-photo-card-error" : ""}`}
        >
          <AvatarUpload
            imageUrl={photoThumb}
            name={form.name}
            t={t}
            onCameraClick={isViewMode ? undefined : () => setShowUploadDrawer(true)}
          />
          <div className="create-profile-photo-details">
            <h3 className="create-profile-photo-title">
              {form.name || t("CORE_COMMON_PROFILE_DETAILS")}
            </h3>
            <span className="create-profile-photo-help">
              {t("PROFILE_PHOTO_UPLOAD_HELP")}
              <span className="create-profile-required-asterisk">*</span>
            </span>
            {errors.photo && (
              <span className="create-profile-photo-error">
                {t(errors.photo)}
              </span>
            )}
            <div className="create-profile-photo-button-row">
              {!isViewMode && (
                <button
                  type="button"
                  onClick={() => setShowUploadDrawer(true)}
                  className={`create-profile-photo-upload-btn ${errors.photo ? "create-profile-photo-upload-btn-error" : ""}`}
                >
                  📷 {t("UPDATE_PHOTO")}
                </button>
              )}
              {photoThumb && !isViewMode && (
                <button
                  type="button"
                  onClick={removeProfilePic}
                  className="create-profile-photo-remove-btn"
                >
                  🗑️ {t("REMOVE_PHOTO")}
                </button>
              )}
            </div>
          </div>
        </div>

        {/* Form Fields: Dynamic 3-Column Per Row Grid */}
        <div className="profile-grid-3col">
          <div className="create-profile-section-title">
            {t("CORE_COMMON_PROFILE_PERSONAL_DETAILS")}
          </div>

          {/* Row 1 */}
          <FormField
            label={t("PROFILE_FIRST_NAME")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            required
            error={errors.firstName}
            t={t}
          >
            <TextInput
              t={t}
              type="text"
              name="firstName"
              value={form.firstName}
              placeholder={t("PROFILE_FIRST_NAME")}
              disable={true}
            />
          </FormField>

          <FormField
            label={t("PROFILE_LAST_NAME")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            t={t}
          >
            <TextInput
              t={t}
              type="text"
              name="lastName"
              value={form.lastName}
              placeholder={t("PROFILE_LAST_NAME")}
              disable={true}
            />
          </FormField>

          <FormField
            label={t("CORE_COMMON_PROFILE_GENDER")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            required
            error={errors.gender}
            t={t}
          >
            <Dropdown
              selected={form.gender}
              select={(v) => setFieldValue("gender", v)}
              option={genderOptions}
              optionKey="name"
              t={t}
              name="gender"
              placeholder={t("SELECT")}
              disable={true}
            />
          </FormField>

          <FormField
            label={t("CORE_COMMON_PROFILE_DOB")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            required
            error={errors.dob}
            t={t}
          >
            <TextInput
              t={t}
              type="text"
              name="dob"
              value={form.dob}
              placeholder="DD/MM/YYYY"
              disable={true}
            />
          </FormField>

          <FormField
            label={t("PROFILE_AGE")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            required
            error={errors.age}
            t={t}
          >
            <TextInput t={t} type="text" name="age" value={getAge(form.dob)} disable={true} />
          </FormField>

          {/* Row 2 */}
          <FormField
            label={t("CORE_COMMON_PROFILE_MOBILE_NUMBER")}
            labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>}
            required
            error={errors.mobileNumber}
            t={t}
          >
            <MobileNumber
              value={form.mobileNumber}
              name="mobileNumber"
              onChange={(v) => setFieldValue("mobileNumber", v)}
              disable={isSelf || !!user?.mobileNumber} // locked when known (applicant, or returned by Aadhaar); otherwise typed in
            />
          </FormField>

          <FormField label={t("CORE_COMMON_PROFILE_ALT_MOBILE_NUMBER")} >
            <MobileNumber
              value={form.altContactNumber}
              name="altContactNumber"
              onChange={(v) => setFieldValue("altContactNumber", v)}
              disable={isViewMode}
            />
          </FormField>

          <FormField label={t("CORE_COMMON_PROFILE_EMAIL")} labelSuffix={<span style={{ color: "#A82227" }}> ({t("PROFILE_AS_PER_AADHAAR")})</span>} required error={errors.emailId} t={t}>
            <TextInput
              t={t}
              type="email"
              name="emailId"
              value={form.emailId}
              placeholder={t("ENTER_EMAIL")}
              onChange={(e) => setFieldValue("emailId", e.target.value)}
              disable={isViewMode}
            />
          </FormField>

          <FormField label={t("PROFILE_RELATIONSHIP_WITH_HOF")} required error={errors.relationshipWithHof} t={t}>
            <Dropdown
              selected={relationshipWithHof}
              select={(v) => {
                setRelationshipWithHof(v);
                setErrors((prev) => ({ ...prev, relationshipWithHof: null }));
              }}
              option={selectableRelationshipData}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode || isInitialFamilyHead}
              optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
            />
          </FormField>

          <FormField label={t("PROFILE_OCCUPATION")} required error={errors.occupation} t={t}>
            <Dropdown
              selected={occupation}
              select={(value) => {
                setOccupation(value);
                setErrors((prev) => ({ ...prev, occupation: null }));
              }}
              option={occupationOptions}
              optionKey="i18nKey"
              t={t}
              style={{ width: "100%" }}
              placeholder={t("PROFILE_SELECT_OCCUPATION")}
              disable={isViewMode}
              optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
            />
          </FormField>

          <div className="create-profile-section-title">
            {t("PROFILE_ADDITIONAL_DETAILS")}
          </div>

          <FormField label={t("PROFILE_BIRTH_LOCATION")} required error={errors.birthLocation} t={t}>
            <Dropdown
              selected={form.birthLocation}
              select={(value) => {
                setForm((prev) => ({
                  ...prev,
                  birthLocation: value,
                  birthCity: null,
                  birthLocality: null,
                  birthVillage: null,
                }));
                setErrors((prev) => ({
                  ...prev,
                  birthLocation: null,
                  birthCity: null,
                  birthLocality: null,
                  birthVillage: null,
                }));
              }}
              option={localityTypeOptions}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {form.birthLocation && (
            <>
            <FormField label={t("PROFILE_BIRTH_DISTRICT")} required error={errors.birthDistrict} t={t}>
              <Dropdown
                selected={district}
                select={(value) => {
                  setDistrict(value);
                  setForm((prev) => ({ ...prev, birthCity: null, birthLocality: null, birthVillage: null }));
                  setErrors((prev) => ({ ...prev, birthDistrict: null, birthCity: null, birthLocality: null }));
                }}
                option={districtOptions}
                optionKey="i18nKey"
                t={t}
                placeholder={t("SELECT")}
                disable={isViewMode}
                optionCardStyles={{ maxHeight: "220px", overflowY: "auto" }}
              />
            </FormField>
              <FormField label={t("PROFILE_BIRTH_CITY")} required error={errors.birthCity} t={t}>
                <Dropdown
                  selected={selectedBirthCity}
                  select={(value) => {
                    setForm((prev) => ({
                      ...prev,
                      birthCity: value,
                      birthLocality: null,
                      birthVillage: null,
                    }));
                    setErrors((prev) => ({
                      ...prev,
                      birthCity: null,
                      birthLocality: null,
                      birthVillage: null,
                    }));
                  }}
                  option={filteredCities}
                  optionKey="i18nKey"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode || isLoadingCities}
                  optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
                />
              </FormField>

              <FormField label={t("PROFILE_BIRTH_LOCALITY")} required error={errors.birthLocality} t={t}>
                <Dropdown
                  selected={selectedBirthLocality}
                  select={(value) => setDropdownValue("birthLocality", value)}
                  option={birthLocalityOptions}
                  optionKey="i18nKey"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode || !form.birthCity || isLoadingLocalities}
                  optionCardStyles={{ overflowY: "auto", maxHeight: "300px" }}
                />
              </FormField>

              {isRuralBirth && (
                <FormField label={t("PROFILE_BIRTH_VILLAGE")} required error={errors.birthVillage} t={t}>
                  <Dropdown
                    selected={form.birthVillage}
                    select={(value) => setDropdownValue("birthVillage", value)}
                    option={villageOptions}
                    optionKey="name"
                    t={t}
                    placeholder={t("SELECT")}
                    disable={isViewMode}
                  />
                </FormField>
              )}
            </>
          )}

          <FormField label={t("PROFILE_VOTER_ENROLLED")} required error={errors.voterEnrolled} t={t}>
            <Dropdown
              selected={form.voterEnrolled}
              select={(value) => setDropdownValue("voterEnrolled", value)}
              option={YES_NO_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>
          {isVoterEnrolled && (
            <>
              <FormField label={t("PROFILE_VOTER_ID_NUMBER")} required error={errors.voterIdNumber} t={t}>
                <div className="profile-voter-id-input-wrap">
                  <TextInput
                    t={t}
                    type="text"
                    name="voterIdNumber"
                    value={form.voterIdNumber}
                    placeholder="ABC1234567"
                    maxlength={10}
                    pattern="[A-Z]{3}[0-9]{7}"
                    className="profile-voter-id-input"
                    onChange={(e) => {
                      const value = e.target.value.slice(0, 10).toUpperCase();
                      const formatError = value ? validators.voterIdNumber(value) : null;
                      setFieldValue("voterIdNumber", value);
                      setVoterIdValidation({ value, status: formatError ? "invalid" : value ? "pending" : "idle" });
                      setErrors((prev) => ({ ...prev, voterIdNumber: formatError }));
                    }}
                    disable={isViewMode}
                  />
                  {voterIdValidation.value === form.voterIdNumber.trim() &&
                    (voterIdValidation.status === "valid" || voterIdValidation.status === "invalid") && (
                      <span
                        className={`profile-voter-id-validation-icon profile-voter-id-validation-icon-${voterIdValidation.status}`}
                        role="img"
                        aria-label={
                          voterIdValidation.status === "valid"
                            ? t("PROFILE_VOTER_ID_VALID")
                            : t(errors.voterIdNumber || "ERR_DEFAULT_INPUT_FIELD_MSG")
                        }
                        title={
                          voterIdValidation.status === "valid"
                            ? t("PROFILE_VOTER_ID_VALID")
                            : t(errors.voterIdNumber || "ERR_DEFAULT_INPUT_FIELD_MSG")
                        }
                      >
                        {voterIdValidation.status === "valid" ? "✓" : "✕"}
                      </span>
                    )}
                </div>
              </FormField>
              <FormField label={t("PROFILE_VOTER_ERO")} required error={errors.voterEro} t={t}>
                <TextInput
                  t={t}
                  type="text"
                  name="voterEro"
                  value={form.voterEro}
                  placeholder={t("PROFILE_VOTER_ERO")}
                  onChange={(e) => setFieldValue("voterEro", e.target.value)}
                  disable={isViewMode}
                />
              </FormField>
              <DocumentUploadCard
                label={t("PROFILE_VOTER_PROOF")}
                required={true}
                showTypeSelector={false}
                file={voterProofFile}
                onFileChange={(file) => {
                  setVoterProofFile(file);
                  setErrors((prev) => ({ ...prev, voterProofFile: null }));
                }}
                error={errors.voterProofFile}
                t={t}
                stateId={stateId}
                disabled={isViewMode}
                showMandatoryFieldsNote
              />
            </>
          )}

          {/* Divyang (appears right after Relationship with HOF) */}
          <FormField label={t("PROFILE_IS_SPECIALLY_ABLED")} required error={errors.speciallyAbled} t={t}>
            <Dropdown
              selected={speciallyAbled}
              select={handleSpeciallyAbledChange}
              option={[{"code": "Yes", "name": t("YES")}, {"code": "No", "name": t("NO")}]}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {isSpeciallyAbled && (
            <FormField label={t("PROFILE_DIVYANG_STATUS")} required error={errors.divyangStatus} t={t}>
              <Dropdown
                selected={form.divyangStatus}
                select={(value) => {
                  setFieldValue("divyangStatus", value);
                  if (value?.code !== "TEMPORARY") {
                    setFieldValue("disabilityPercentage", "");
                    setFieldValue("disabilityValidUntil", "");
                    setErrors((prev) => ({ ...prev, disabilityValidUntil: null }));
                  }
                }}
                option={divyangStatusOptions}
                optionKey="name"
                t={t}
                placeholder={t("SELECT")}
                disable={isViewMode}
              />
            </FormField>
          )}

          {/* Divyang Proof appears in the next column dynamically when Divyang is Yes */}
          {isSpeciallyAbled && (
            <>
              <FormField label={t("PROFILE_DISABILITY_TYPE")} required error={errors.disabilityType} t={t}>
                <Dropdown
                  selected={form.disabilityType}
                  select={(value) => setDropdownValue("disabilityType", value)}
                  option={disabilityTypeOptions}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              {isTemporaryDivyang && (
                <FormField label={t("PROFILE_DISABILITY_PERCENTAGE")} required error={errors.disabilityPercentage} t={t}>
                  <TextInput
                    t={t}
                    type="text"
                    inputMode="numeric"
                    name="disabilityPercentage"
                    value={form.disabilityPercentage}
                    placeholder={t("PROFILE_DISABILITY_PERCENTAGE")}
                    onChange={(e) => {
                      const raw = e.target.value.replace(/\D/g, "").slice(0, 3);
                      const clamped = raw === "" ? "" : String(Math.min(Number(raw), 100));
                      setFieldValue("disabilityPercentage", clamped);
                    }}
                    disable={isViewMode}
                  />
                </FormField>
              )}
              <FormField label={t("PROFILE_DISABILITY_ISSUER")} required error={errors.disabilityIssuer} t={t}>
                <Dropdown
                  t={t}
                  name="disabilityIssuer"
                  selected={getSelectedOption(form.disabilityIssuer, certificateIssuerOptions)}  // ← resolve string → object
                  select={(value) => setFieldValue("disabilityIssuer", value)}                   // ← save full object
                  option={certificateIssuerOptions}
                  optionKey="name"
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              {isTemporaryDivyang && (
                <FormField label={t("PROFILE_DISABILITY_VALID_UNTIL")} required error={errors.disabilityValidUntil} t={t}>
                  <DatePicker
                    date={form.disabilityValidUntil}
                    onChange={(value) => {
                      if (value && !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
                        setForm((prev) => ({ ...prev, disabilityValidUntil: "" }));
                        setErrors((prev) => ({
                          ...prev,
                          disabilityValidUntil: "PROFILE_DISABILITY_VALIDITY_REQUIRED",
                        }));
                        return;
                      }
                      setForm((prev) => ({ ...prev, disabilityValidUntil: value }));
                      setErrors((prev) => ({
                        ...prev,
                        disabilityValidUntil: getDisabilityValidUntilError(value),
                      }));
                    }}
                    placeholder="DD/MM/YYYY"
                    min={getTomorrow()}
                    max="9999-12-31"
                    disabled={isViewMode}
                  />
                </FormField>
              )}
              <DocumentUploadCard
                label={t("PROFILE_DISABILITY_PROOF")}
                required={true}
                options={disabilityDocumentOptions}
                selectedType={disabilityProofType}
                onSelectType={(v) => {
                  setDisabilityProofType(v);
                  setErrors((prev) => ({ ...prev, disabilityProofType: null }));
                }}
                typePlaceholder={t("SELECT")}
                file={disabilityProofFile}
                onFileChange={(f) => {
                  setDisabilityProofFile(f);
                  setErrors((prev) => ({ ...prev, disabilityProofFile: null }));
                }}
                error={errors.disabilityProofType || errors.disabilityProofFile}
                t={t}
                stateId={stateId}
                disabled={isViewMode}
                showMandatoryFieldsNote
              />
            </>
          )}

          {/* Caste follows in the next available column */}
          <FormField label={t("PROFILE_CASTE")} required error={errors.caste} t={t}>
            <Dropdown
              selected={caste}
              select={handleCasteChange}
              option={CASTE_CATEGORY_OPTIONS}
              optionKey="name"
              t={t}
              placeholder={t("SELECT")}
              disable={isViewMode}
            />
          </FormField>

          {/* Caste Certificate appears in the next column dynamically when Caste is not General */}
          {needsCasteProof && (
            <DocumentUploadCard
              label={t("PROFILE_CATEGORY_CERTIFICATE")}
              required={true}
              options={casteDocumentOptions}
              selectedType={casteProofType}
              onSelectType={(v) => {
                setCasteProofType(v);
                setErrors((prev) => ({ ...prev, casteProofType: null }));
              }}
              typePlaceholder={t("SELECT")}
              file={casteProofFile}
              onFileChange={(f) => {
                setCasteProofFile(f);
                setErrors((prev) => ({ ...prev, casteProofFile: null }));
              }}
              error={errors.casteProofType || errors.casteProofFile}
              t={t}
              stateId={stateId}
              disabled={isViewMode}
              showMandatoryFieldsNote
            />
          )}

          {/* Identity Proof (Always Shown, shifts dynamically) */}
          <DocumentUploadCard
            label={t("PROFILE_IDENTITY_PROOF")}
            required={true}
            options={identityProof}
            selectedType={identityProofType}
            onSelectType={(v) => {
              setIdentityProofType(v);
              setErrors((prev) => ({ ...prev, identityProofType: null }));
            }}
            typePlaceholder={t("SELECT")}
            file={identityProofFile}
            onFileChange={(f) => {
              setIdentityProofFile(f);
              setErrors((prev) => ({ ...prev, identityProofFile: null }));
            }}
            error={errors.identityProofType || errors.identityProofFile}
            t={t}
            stateId={stateId}
            disabled={isViewMode}
            showMandatoryFieldsNote
          />

          {/* Date of Birth Proof (Always Shown, shifts dynamically) */}
          <DocumentUploadCard
            label={t("PROFILE_DOB_PROOF")}
            required={true}
            options={birthDocument}
            selectedType={birthProofType}
            onSelectType={(v) => {
              setBirthProofType(v);
              setForm((prev) => ({ ...prev, birthProofMetadata: {} }));
              setErrors((prev) => ({ ...prev, birthProofType: null }));
            }}
            typePlaceholder={t("SELECT")}
            file={birthProofFile}
            onFileChange={(f) => {
              setBirthProofFile(f);
              setErrors((prev) => ({ ...prev, birthProofFile: null }));
            }}
            error={errors.birthProofType || errors.birthProofFile}
            t={t}
            stateId={stateId}
            disabled={isViewMode}
            showMandatoryFieldsNote
          />
          {isBirthCertificate && (
            <>
              <FormField label={t("PROFILE_BIRTH_REGISTRATION_DATE")} required error={errors["birthProofMetadata.registrationDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.registrationDate || ""} onChange={(value) => setBirthProofMetadata("registrationDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_BIRTH_REGISTRATION_NUMBER")} required error={errors["birthProofMetadata.registrationNumber"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.registrationNumber || ""} onChange={(e) => setBirthProofMetadata("registrationNumber", e.target.value)} disable={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_REGISTERED_FROM_State")} required error={errors["birthProofMetadata.registeredFromState"]} t={t}>
                <Dropdown
                  selected={form.birthProofMetadata.registeredFromState}
                  select={(value) => setBirthProofMetadata("registeredFromState", value)}
                  option={YES_NO_OPTIONS}
                  optionKey="name"
                  t={t}
                  placeholder={t("SELECT")}
                  disable={isViewMode}
                />
              </FormField>
              {form.birthProofMetadata.registeredFromState?.code === "YES" && (
                <FormField label={t("PROFILE_REGISTRATION_OFFICER_DESIGNATION")} required error={errors["birthProofMetadata.registrationOfficer"]} t={t}>
                  <Dropdown
                    selected={form.birthProofMetadata.registrationOfficer}
                    select={(value) => setBirthProofMetadata("registrationOfficer", value)}
                    option={registrationOfficerDesignationOptions}
                    optionKey="name"
                    t={t}
                    placeholder={t("SELECT")}
                    disable={isViewMode}
                  />
                </FormField>
              )}
            </>
          )}
          {isMatricProof && (
            <>
              <FormField label={t("PROFILE_DATE_OF_ISSUE")} required error={errors["birthProofMetadata.issueDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.issueDate || ""} onChange={(value) => setBirthProofMetadata("issueDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_CERTIFICATE_NUMBER")} required error={errors["birthProofMetadata.certificateNumber"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.certificateNumber || ""} onChange={(e) => setBirthProofMetadata("certificateNumber", e.target.value)} disable={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_SCHOOL_EDUCATION_BOARD")} required error={errors["birthProofMetadata.board"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.board || ""} onChange={(e) => setBirthProofMetadata("board", e.target.value)} disable={isViewMode} />
              </FormField>
            </>
          )}
          {isSchoolProof && (
            <>
              <FormField label={t("PROFILE_DATE_OF_ISSUE")} required error={errors["birthProofMetadata.issueDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.issueDate || ""} onChange={(value) => setBirthProofMetadata("issueDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_SCHOOL_EDUCATION_BOARD")} required error={errors["birthProofMetadata.board"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.board || ""} onChange={(e) => setBirthProofMetadata("board", e.target.value)} disable={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_SCHOOL_NAME")} required error={errors["birthProofMetadata.schoolName"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.schoolName || ""} onChange={(e) => setBirthProofMetadata("schoolName", e.target.value)} disable={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_SCHOOL_STATE")} required error={errors["birthProofMetadata.schoolState"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.schoolState || ""} onChange={(e) => setBirthProofMetadata("schoolState", e.target.value)} disable={isViewMode} />
              </FormField>
            </>
          )}
          {isPassportProof && (
            <>
              <FormField label={t("PROFILE_PASSPORT_ISSUE_DATE")} required error={errors["birthProofMetadata.issueDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.issueDate || ""} onChange={(value) => setBirthProofMetadata("issueDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_PASSPORT_EXPIRY_DATE")} required error={errors["birthProofMetadata.expiryDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.expiryDate || ""} onChange={(value) => setBirthProofMetadata("expiryDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_PASSPORT_PLACE_OF_ISSUE")} required error={errors["birthProofMetadata.placeOfIssue"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.placeOfIssue || ""} onChange={(e) => setBirthProofMetadata("placeOfIssue", e.target.value)} disable={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_PASSPORT_NUMBER")} required error={errors["birthProofMetadata.passportNumber"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.passportNumber || ""} onChange={(e) => setBirthProofMetadata("passportNumber", e.target.value)} disable={isViewMode} />
              </FormField>
            </>
          )}
          {isElectoralProof && (
            <>
              <FormField label={t("PROFILE_DATE_OF_ISSUE")} required error={errors["birthProofMetadata.issueDate"]} t={t}>
                <DatePicker date={form.birthProofMetadata.issueDate || ""} onChange={(value) => setBirthProofMetadata("issueDate", value)} placeholder="DD/MM/YYYY" disabled={isViewMode} />
              </FormField>
              <FormField label={t("PROFILE_ELECTORAL_REGISTRATION_OFFICER_STATE")} required error={errors["birthProofMetadata.electoralOfficer"]} t={t}>
                <TextInput t={t} type="text" value={form.birthProofMetadata.electoralOfficer || ""} onChange={(e) => setBirthProofMetadata("electoralOfficer", e.target.value)} disable={isViewMode} />
              </FormField>
            </>
          )}
        </div>
      </FormStep>

      {/* UploadDrawer for Photo */}
      {showUploadDrawer && (
        <UploadDrawer
          setProfilePic={handlePhotoUploaded}
          closeDrawer={() => setShowUploadDrawer(false)}
          userType="citizen"
          removeProfilePic={removeProfilePic}
          showToast={(type, message) => showToast(type === "error", message)}
        />
      )}

      {/* Toast Notification Container */}
      {toast && (
        <div className="profile-toast-container">
          <Toast key={toast.id} error={toast.error} label={toast.label} duration={2000} onClose={() => setToast(null)} />
        </div>
      )}
    </React.Fragment>
  );
};

export default CreateProfile;
