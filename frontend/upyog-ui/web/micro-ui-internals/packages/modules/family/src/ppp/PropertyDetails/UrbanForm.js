import React, { useEffect, useState } from "react";
import { Card, CardLabel, Dropdown, Loader, OTPInput, SearchIconSvg, SubmitBar, TextInput } from "@nudmcdgnpm/digit-ui-react-components";
import { useTranslation } from "react-i18next";
import { OTP_LENGTH } from "../../utils/constants";

/**
 * Gets the display name for a property's active owners.
 *
 * @param {object} property Property Tax search result.
 * @returns {string} Owner name or comma-separated active owner names.
 */
const getOwnerName = (property) => {
  if (property.ownerName) return property.ownerName;
  return property.owners
    ?.filter((owner) => owner.status !== "INACTIVE")
    .map((owner) => owner.name)
    .filter(Boolean)
    .join(", ") || "";
};

/**
 * Builds a readable address from a property or its address fields.
 *
 * @param {object} property Property Tax search result.
 * @returns {string} Property address.
 */
const getPropertyAddress = (property) => {
  if (typeof property.propertyAddress === "string") return property.propertyAddress;

  const address = property.address || {};
  return [
    address.doorNo,
    address.street,
    address.locality?.name || address.locality?.area || address.locality?.code,
    address.city?.name || address.city,
    address.pincode,
  ].filter(Boolean).join(", ");
};

const getOwnerMobile = (owner) =>
  owner.mobileNumber || owner.mobile || owner.ownerMobileNumber || owner.mobileNo || "";

const maskMobile = (mobile) => {
  const digits = String(mobile || "").replace(/\D/g, "");
  return digits.length >= 4 ? `${"*".repeat(Math.max(0, digits.length - 4))}${digits.slice(-4)}` : "****";
};

const getPropertyApiError = (error, t) =>
  error?.response?.data?.Errors?.[0]?.message ||
  error?.response?.data?.message ||
  error?.message ||
  t("PROFILE_PROPERTY_VERIFICATION_FAILED");

/**
 * Searches Property Tax records and lets the user add and manage urban properties.
 *
 * @param {object} props Component props.
 * @param {object} [props.data={}] Existing property details.
 * @param {Function} props.onChange Callback invoked when the property selection changes.
 * @param {boolean} [props.disabled=false] Whether property search and editing are disabled.
 * @param {string[]} [props.existingPropertyIds=[]] Property IDs already in the portfolio, used to block duplicates.
 * @description Searches by exact Property ID; an empty result displays a prominent
 * "Property not found" alert, while request failures display a separate search error.
 * @returns {JSX.Element} The urban property search form and property cards.
 */
const UrbanPropertyForm = ({ data = {}, onChange, disabled = false, existingPropertyIds = [] }) => {
  const { t } = useTranslation();
  const [propertyId, setPropertyId] = useState("");
  const navigate = Digit.Hooks.useCustomNavigate();
  const [searched, setSearched] = useState(false);
  const [searchError, setSearchError] = useState(false);
  const [resultsCount, setResultsCount] = useState(0);
  const [duplicateProperty, setDuplicateProperty] = useState(false);
  const [candidate, setCandidate] = useState(null);
  const [ownerOptions, setOwnerOptions] = useState([]);
  const [selectedOwner, setSelectedOwner] = useState(null);
  const [ownerSelectionRequired, setOwnerSelectionRequired] = useState(false);
  const [otpReference, setOtpReference] = useState("");
  const [maskedMobile, setMaskedMobile] = useState("");
  const [otp, setOtp] = useState("");
  const [verificationError, setVerificationError] = useState("");
  const [propertyCards, setPropertyCards] = useState(() => {
    if (data.properties?.length) return data.properties;
    if (data.propertyId) {
      return [{
        propertyId: data.propertyId,
        propertyTaxAmount: data.propertyTaxAmount ?? 0,
        ownerName: data.ownerName,
        propertyAddress: data.propertyAddress,
        status: data.status,
        tenantId: data.tenantId,
        ownershipCategory: data.ownershipCategory || "",
        consentToken: data.consentToken || "",
        consentExpiresAt: data.consentExpiresAt || 0,
        ownershipVerified: data.ownershipVerified || false,
      }];
    }
    return [];
  });
  const [isLoading, setIsLoading] = useState(false);
  const [isVerifying, setIsVerifying] = useState(false);

  useEffect(() => {
    if (data.properties?.length) {
      setPropertyCards(data.properties);
    } else if (data.propertyId) {
      setPropertyCards([{
        propertyId: data.propertyId,
        propertyTaxAmount: data.propertyTaxAmount ?? 0,
        ownerName: data.ownerName,
        propertyAddress: data.propertyAddress,
        status: data.status,
        tenantId: data.tenantId,
        ownershipCategory: data.ownershipCategory || "",
        consentToken: data.consentToken || "",
        consentExpiresAt: data.consentExpiresAt || 0,
        ownershipVerified: data.ownershipVerified || false,
      }]);
    } else {
      setPropertyCards([]);
    }

    if (data.properties?.some((property) => property.consentToken)) {
      setCandidate(null);
      setOtpReference("");
      setOtp("");
    }
  }, [data.properties, data.propertyId, data.consentToken, data.consentExpiresAt]);

  const publishProperties = (properties) => {
    const selectedProperty = properties[0];
    onChange({
      properties,
      propertyId: selectedProperty?.propertyId || "",
      propertyTaxAmount: selectedProperty?.propertyTaxAmount ?? null,
      ownerName: selectedProperty?.ownerName || "",
      propertyAddress: selectedProperty?.propertyAddress || "",
      status: selectedProperty?.status || "",
      tenantId: selectedProperty?.tenantId || "",
      ownershipType: "INDIVIDUAL",
      ownershipCategory: selectedProperty?.ownershipCategory || "",
      consentToken: selectedProperty?.consentToken || "",
      consentExpiresAt: selectedProperty?.consentExpiresAt || 0,
      ownershipVerified: selectedProperty?.ownershipVerified || false,
    });
  };

  const handleSearchInputChange = (event) => {
    setPropertyId(event.target.value);
    setSearched(false);
    setSearchError(false);
    setDuplicateProperty(false);
    setResultsCount(0);
    setCandidate(null);
    setOwnerOptions([]);
    setSelectedOwner(null);
    setOwnerSelectionRequired(false);
    setOtpReference("");
    setOtp("");
    setVerificationError("");
  };

  const sendOtp = async (property, owner) => {
    const rawOwnerMobile = owner ? getOwnerMobile(owner) : "";
    const ownerMobileNumber = String(rawOwnerMobile).replace(/\D/g, "").slice(-10);
    if (owner && !/^\d{10}$/.test(ownerMobileNumber)) {
      setVerificationError(t("PROFILE_PROPERTY_OWNER_MOBILE_MISSING"));
      return;
    }

    setIsLoading(true);
    setVerificationError("");
    try {
      const response = await Digit.FamilyService.sendUrbanPropertyOtp({
        tenantId: property.tenantId || Digit.ULBService.getCurrentTenantId(),
        propertyId: property.propertyId,
        ...(ownerMobileNumber && { ownerMobileNumber }),
      });
      const reference = response?.referenceId || response?.otpReference;
      if (!reference) throw new Error(t("OTP_REFERENCE_MISSING"));
      setOtpReference(reference);
      setMaskedMobile(response?.maskedMobileNumber || maskMobile(ownerMobileNumber));
      setOtp("");
    } catch (error) {
      setOtpReference("");
      if (error?.response?.data?.Errors?.[0]?.code === "OWNER_SELECTION_REQUIRED") {
        setOwnerSelectionRequired(true);
      }
      setVerificationError(getPropertyApiError(error, t));
    } finally {
      setIsLoading(false);
    }
  };

  const handleSearch = async (searchValue = propertyId) => {
    const searchId = searchValue.trim();
    if (!searchId || isLoading) return;

    setIsLoading(true);
    setCandidate(null);
    setOwnerOptions([]);
    setSelectedOwner(null);
    setOwnerSelectionRequired(false);
    setOtpReference("");
    setOtp("");
    setVerificationError("");
    setSearched(true);
    setSearchError(false);
    setResultsCount(0);

    try {
      const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
      const response = await Digit.PTService.search({
        tenantId,
        filters: {
          propertyIds: searchId,
          limit: 5,
          sortOrder: "ASC",
          sortBy: "createdTime",
          offset: 0,
          status: "ACTIVE",
        },
      });

      const results = response?.Properties || [];
      const property = results.find((result) =>
        String(result.propertyId || "").toLowerCase() === searchId.toLowerCase()
      );

      if (!property) {
        setPropertyCards([]);
        publishProperties([]);
        setResultsCount(0);
        return;
      }

      const foundProperty = {
        propertyId: property.propertyId,
        tenantId: property.tenantId || tenantId,
        propertyTaxAmount: property.propertyTaxAmount ?? property.taxAmount ?? 0,
        ownerName: getOwnerName(property),
        propertyAddress: getPropertyAddress(property),
        status: property.status,
        ownershipCategory: property.ownershipCategory || "",
        consentToken: "",
        consentExpiresAt: 0,
      };
      const alreadyAdded = existingPropertyIds
        .some((id) => id && String(id).toLowerCase() === String(foundProperty.propertyId).toLowerCase());
      if (alreadyAdded) {
        setDuplicateProperty(true);
        setResultsCount(1);
        return;
      }

      setDuplicateProperty(false);
      setCandidate(foundProperty);
      setOtpReference("");
      setOtp("");
      setVerificationError("");
      const activeOwners = (property.owners || []).filter((owner) => owner.status !== "INACTIVE");
      const options = activeOwners.map((owner, index) => ({
        ...owner,
        code: String(index),
        name: `${owner.name || t("PROFILE_PROPERTY_OWNER")} (${maskMobile(getOwnerMobile(owner))})`,
      }));
      setOwnerOptions(options);
      setSelectedOwner(options.length === 1 ? options[0] : null);
      setResultsCount(results.length);
    } catch (error) {
      console.error("Property search failed:", error);
      setSearchError(true);
    } finally {
      setIsLoading(false);
    }
  };

  const handleOwnerChange = (owner) => {
    setSelectedOwner(owner);
    setVerificationError("");
  };

  const handleVerifyOtp = async () => {
    if (!candidate || !otpReference || otp.length !== OTP_LENGTH || isVerifying) return;

    setIsVerifying(true);
    setVerificationError("");
    try {
      const response = await Digit.FamilyService.verifyUrbanPropertyOtp({
        tenantId: candidate.tenantId || Digit.ULBService.getCurrentTenantId(),
        propertyId: candidate.propertyId,
        referenceId: otpReference,
        otp,
      });
      if (response?.verified !== true || !response?.propertyConsentToken) {
        throw new Error(t("PROPERTY_CONSENT_TOKEN_MISSING"));
      }

      const verifiedProperty = {
        ...candidate,
        propertyId: response.propertyId || candidate.propertyId,
        tenantId: response.tenantId || candidate.tenantId,
        consentToken: response.propertyConsentToken,
        consentExpiresAt: Number(response.expiresAt) || 0,
        ownershipVerified: true,
        ownershipType: "INDIVIDUAL",
      };
      const nextProperties = [verifiedProperty];
      setPropertyCards(nextProperties);
      setCandidate(null);
      publishProperties(nextProperties);
      setOtpReference("");
      setOtp("");
    } catch (error) {
      setVerificationError(getPropertyApiError(error, t));
      setOtp("");
      if (error?.response?.data?.Errors?.[0]?.code === "ERROR_MAX_OTP_ATTEMPTS_EXCEEDED") {
        setOtpReference("");
      }
    } finally {
      setIsVerifying(false);
    }
  };

  const handleSearchKeyDown = (event) => {
    if (event.key === "Enter") {
      event.preventDefault();
      handleSearch();
    }
  };

  return (
    <div className="urban-property-form-container">
      {!disabled && (
        <div className="urban-property-form-field">
          <label className="profile-form-label">{t("PROFILE_SEARCH_LINK_PROPERTY_ID")}</label>
          <div className="urban-property-form-search-row profile-property-urban-search-row">
            <TextInput
              className="urban-property-form-search-input"
              value={propertyId}
              onChange={handleSearchInputChange}
              onKeyDown={handleSearchKeyDown}
              placeholder={t("PROPERTY_SEARCH_BY_PROPERTY_ID")}
              signature={true}
              signatureImg={
                <SearchIconSvg
                  className="signature-img"
                  onClick={() => handleSearch()}
                />
              }
            />
            <button
              type="button"
              className="profile-btn-primary urban-property-form-search-btn"
              onClick={() => handleSearch()}
              disabled={isLoading || !propertyId.trim()}
            >
              {t("CS_COMMON_SUBMIT")}
            </button>
          </div>
          <div className="urban-property-create-wrap">
            <span>{t("PROFILE_NOT_ABLE_TO_FIND_PROPERTY")}</span>{" "}
            <button
              type="button"
              className="card-text-button cp urban-property-register-link"
              onClick={() => navigate("/upyog-ui/citizen/pt/property/new-application/info")}
            >
              {t("PROFILE_CLICK_HERE_TO_REGISTER_PROPERTY")}
            </button>
          </div>
          {isLoading && <Loader />}
          {searchError && (
            <div className="urban-property-no-property" role="alert">
              {t("PROFILE_PROPERTY_SEARCH_FAILED")}
            </div>
          )}
          {searched && !isLoading && !searchError && resultsCount === 0 && (
            <div className="urban-property-no-property urban-property-not-found" role="alert">
              {t("PROFILE_NO_PROPERTY_FOUND")}
            </div>
          )}
          {duplicateProperty && (
            <div className="urban-property-duplicate-error" role="alert">
              {t("PROFILE_PROPERTY_ALREADY_ADDED")}
            </div>
          )}
        </div>
      )}

      {candidate && !disabled && (
        <Card className="profile-property-urban-card">
          <div className="urban-property-card-details">
            <div className="urban-property-card-field">
              <div className="urban-property-card-label">{t("PROFILE_PROPERTY_ID")}</div>
              <div className="urban-property-card-value">{candidate.propertyId}</div>
            </div>
            <div className="urban-property-card-field">
              <div className="urban-property-card-label">{t("PROFILE_PROPERTY_ADDRESS")}</div>
              <div className="urban-property-card-value">{candidate.propertyAddress || t("PROFILE_NOT_APPLICABLE")}</div>
            </div>
            <div className="urban-property-card-field">
              <div className="urban-property-card-label">{t("PROFILE_OWNER_NAME")}</div>
              <div className="urban-property-card-value">{candidate.ownerName || t("PROFILE_NOT_APPLICABLE")}</div>
            </div>
          </div>
          {(ownerOptions.length > 1 || ownerSelectionRequired) && !otpReference && (
            <div className="urban-property-form-field">
              <CardLabel>{t("PROFILE_SELECT_PROPERTY_OWNER")}</CardLabel>
              <Dropdown
                selected={selectedOwner}
                select={handleOwnerChange}
                option={ownerOptions}
                optionKey="name"
                placeholder={t("PROFILE_SELECT_PROPERTY_OWNER")}
              />
              <SubmitBar
                label={t("PROFILE_SEND_PROPERTY_OTP")}
                onSubmit={() => sendOtp(candidate, selectedOwner)}
                disabled={!selectedOwner || isLoading}
              />
            </div>
          )}
          {ownerOptions.length <= 1 && !ownerSelectionRequired && !otpReference && !isLoading && (
            <SubmitBar
              label={t("PROFILE_SEND_PROPERTY_OTP") }
              onSubmit={() => sendOtp(candidate, selectedOwner || (ownerOptions.length === 1 ? ownerOptions[0] : undefined))}
            />
          )}
          {otpReference && (
            <div className="urban-property-form-field">
              <CardLabel className="urban-property-otp-sent">
                {t("PROFILE_PROPERTY_OTP_SENT", {
                  mobile: maskedMobile,
                })}
              </CardLabel>
              <OTPInput length={OTP_LENGTH} onChange={setOtp} value={otp} />
              <SubmitBar
                label={t("CORE_COMMON_VERIFY_OTP")}
                onSubmit={handleVerifyOtp}
                disabled={otp.length !== OTP_LENGTH || isVerifying}
              />
              <div className="urban-property-resend-prompt">
                {t("CS_RESEND_OTP_PROMPT")}{" "}
                <button
                  type="button"
                  className="card-text-button cp urban-property-resend-button"
                  onClick={() => sendOtp(candidate, selectedOwner || (ownerOptions.length === 1 ? ownerOptions[0] : undefined))}
                  disabled={isLoading || isVerifying}
                >
                  {t("CS_RESEND_OTP")}
                </button>
              </div>
            </div>
          )}
          {isLoading && <Loader />}
          {verificationError && (
            <div className="urban-property-no-property" role="alert">{verificationError}</div>
          )}
        </Card>
      )}

      {propertyCards.length > 0 && (
        <div className="urban-property-results">
          {propertyCards.map((property) => {
            const propertyIdValue = property.propertyId || "";
            const status = property.status
              ? property.status.charAt(0) + property.status.slice(1).toLowerCase()
              : t("PROFILE_NOT_APPLICABLE");

            return (
              <Card
                key={propertyIdValue}
                className="profile-property-urban-card urban-property-card urban-property-card-with-actions"
              >
                <div className="urban-property-card-details">
                  {[
                    [t("PROFILE_PROPERTY_TAX_AMOUNT"), `₹ ${property.propertyTaxAmount ?? 0}`],
                    [t("PROFILE_PROPERTY_ID"), propertyIdValue || t("PROFILE_NOT_APPLICABLE")],
                    [t("PROFILE_OWNER_NAME"), property.ownerName || t("PROFILE_NOT_APPLICABLE")],
                    [t("PROFILE_PROPERTY_ADDRESS"), property.propertyAddress || t("PROFILE_NOT_APPLICABLE")],
                    [t("PROFILE_STATUS"), status],
                  ].map(([label, value]) => (
                    <div key={label} className="urban-property-card-field">
                      <div className="urban-property-card-label">{label}</div>
                      <div className="urban-property-card-value">{value}</div>
                    </div>
                  ))}
                </div>
                {property.ownershipVerified ||
                (property.consentToken && Number(property.consentExpiresAt) > Date.now()) ? (
                  <div className="urban-property-default-btn">{t("PROFILE_PROPERTY_OWNERSHIP_VERIFIED")}</div>
                ) : (
                  <div className="urban-property-no-property" role="alert">
                    {t("PROFILE_PROPERTY_REVERIFY_REQUIRED")}
                    {!disabled && (
                      <button
                        type="button"
                        className="card-text-button cp"
                        onClick={() => {
                          setPropertyId(propertyIdValue);
                          setCandidate(null);
                          setOtpReference("");
                          setOtp("");
                          setVerificationError("");
                          handleSearch(propertyIdValue);
                        }}
                      >
                        {t("PROFILE_VERIFY_PROPERTY_OWNERSHIP")}
                      </button>
                    )}
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      )}

    </div>
  );
};

export default UrbanPropertyForm;
