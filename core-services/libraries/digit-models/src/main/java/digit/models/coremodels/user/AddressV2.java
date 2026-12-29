package digit.models.coremodels.user;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import digit.models.coremodels.user.enums.AdditionalInfoKey;
import digit.models.coremodels.user.enums.AddressType;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import org.apache.commons.lang3.StringUtils;

import java.util.Date;
import java.util.Map;

/**
 * V2 user address contract shared across DIGIT/UPYOG services.
 * <p>
 * Replaces the legacy {@link Address} model (retained only for backward compatibility with
 * {@link User}) and mirrors the V2 address fields persisted by {@code egov-user}
 * ({@code org.egov.user.domain.model.Address}).
 */
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@EqualsAndHashCode(of = {"id"})
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressV2 {
    // Identifiers & tenancy
    private Long id;
    private String uuid;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Long userId;
    private String tenantId;
    private Long version;

    // Address & location details
    @JsonAlias({"houseNo", "doorNo", "addressNumber"})
    private String houseNumber;
    @JsonAlias("buildingName")
    private String houseName;
    @JsonAlias("street")
    private String streetName;
    @NotBlank
    @JsonAlias("addressLine1")
    private String address;
    @JsonAlias("addressLine2")
    private String address2;
    private String landmark;
    @JsonAlias("localityCode")
    private String locality;
    private String ward;
    @NotBlank
    @JsonAlias("cityCode")
    private String city;
    @NotBlank
    @JsonAlias("pincode")
    private String pinCode;
    private Double latitude;
    private Double longitude;

    // Type & status
    private AddressType type;
    private String addressType;
    private String status;

    // Document / attachment
    @JsonProperty("filestoreId")
    private String filestoreId;

    // Audit fields
    private Long createdBy;
    private Date createdDate;
    private Long LastModifiedBy;
    private Date LastModifiedDate;

    /**
     * Extensible non-PII JSON object ({@link Map}) metadata associated with this address
     * (stored unencrypted as JSONB in {@code additional_info}).
     */
    private Object additionalInfo;

    /**
     * Checks if pinCode, city, or address length violates database constraints.
     *
     * @return true if any field exceeds allowed lengths
     */
    @JsonIgnore
    boolean isInvalid() {
        return isPinCodeInvalid()
                || isCityInvalid()
                || isAddressInvalid();
    }

    /**
     * Checks if at least one address component is populated.
     *
     * @return true if pinCode, city, or address is non-empty
     */
    @JsonIgnore
    public boolean isNotEmpty() {
        return StringUtils.isNotEmpty(pinCode)
                || StringUtils.isNotEmpty(city)
                || StringUtils.isNotEmpty(address);
    }

    /**
     * Validates if mandatory address fields are present when mandatory field validation is enabled.
     *
     * @param mandatoryFieldsEnabled whether mandatory field validation is enabled
     * @return true if validation fails, false otherwise
     */
    @JsonIgnore
    public boolean isMandatoryFieldsMissing(boolean mandatoryFieldsEnabled) {
        if (!mandatoryFieldsEnabled) {
            return false; // Skip validation if not enabled
        }

        // Check if any of the mandatory fields are null or empty
        return StringUtils.isEmpty(city)
                || StringUtils.isEmpty(pinCode)
                || StringUtils.isEmpty(address);
    }

    /**
     * Validates {@code additionalInfo} on this address instance.
     *
     * @throws IllegalArgumentException if {@code additionalInfo} is non-null and not a JSON object ({@link Map})
     */
    public void validateAdditionalInfo() {
        validateAdditionalInfo(this.additionalInfo);
    }

    /**
     * Validates that {@code additionalInfo} (when non-null) is a JSON object ({@link Map})
     * containing only keys defined in {@link AdditionalInfoKey}.
     * <p>
     * Note: This key allow-list is intentionally narrower for {@code digit-models} consumers
     * and is not enforced on write by {@code egov-user} (which only validates that
     * {@code additionalInfo} is a JSON object).
     *
     * @param additionalInfo the metadata object to validate
     * @throws IllegalArgumentException if validation fails
     */
    public static void validateAdditionalInfo(Object additionalInfo) {
        if (additionalInfo == null) {
            return;
        }
        if (!(additionalInfo instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("additionalInfo must be a JSON object");
        }
        Map<?, ?> map = (Map<?, ?>) additionalInfo;
        for (Object key : map.keySet()) {
            if (!(key instanceof String keyStr) || AdditionalInfoKey.fromValue(keyStr) == null) {
                throw new IllegalArgumentException("Invalid additionalInfo key: " + key);
            }
        }
    }

    /**
     * Checks if pincode length exceeds maximum permitted length (10 chars).
     *
     * @return true if pincode length is greater than 10
     */
    @JsonIgnore
    boolean isPinCodeInvalid() {
        return pinCode != null && pinCode.length() > 10;
    }

    /**
     * Checks if city name exceeds maximum permitted length (300 chars).
     *
     * @return true if city length is greater than 300
     */
    @JsonIgnore
    boolean isCityInvalid() {
        return city != null && city.length() > 300;
    }

    /**
     * Checks if address line exceeds maximum permitted length (300 chars).
     *
     * @return true if address length is greater than 300
     */
    @JsonIgnore
    boolean isAddressInvalid() {
        return address != null && address.length() > 300;
    }

    /**
     * Compatibility getter for {@code userUuid} mapping to {@code uuid}.
     *
     * @return the user UUID string
     */
    @JsonIgnore
    public String getUserUuid() {
        return this.uuid;
    }

    /**
     * Compatibility setter for {@code userUuid} mapping to {@code uuid}.
     *
     * @param userUuid the user UUID string
     */
    public void setUserUuid(String userUuid) {
        this.uuid = userUuid;
    }

    /**
     * Sets the {@link AddressType} enum and synchronizes {@code addressType} (clearing on {@code null}).
     *
     * @param type address type enum
     */
    public void setType(AddressType type) {
        this.type = type;
        this.addressType = type != null ? type.name() : null;
    }

    /**
     * Sets address type by string name and synchronizes {@code type} (clearing on {@code null}).
     *
     * @param addressType address type string
     */
    public void setAddressType(String addressType) {
        this.addressType = addressType;
        this.type = addressType != null ? AddressType.fromValue(addressType) : null;
    }

    /**
     * Returns the {@link AddressType} enum, resolving from {@code addressType} if needed without mutating state.
     *
     * @return address type enum
     */
    public AddressType getType() {
        if (this.type != null) {
            return this.type;
        }
        return this.addressType != null ? AddressType.fromValue(this.addressType) : null;
    }

    /**
     * Returns the address type string name, resolving from {@code type} if needed without mutating state.
     *
     * @return address type string name
     */
    public String getAddressType() {
        if (this.addressType != null) {
            return this.addressType;
        }
        return this.type != null ? this.type.name() : null;
    }

    /**
     * Clears server-owned fields before persisting or publishing client-supplied address data.
     */
    @JsonIgnore
    public void clearServerOwnedFields() {
        this.id = null;
        this.uuid = null;
        this.userId = null;
        this.tenantId = null;
        this.status = null;
        this.version = null;
        this.createdBy = null;
        this.createdDate = null;
        this.LastModifiedBy = null;
        this.LastModifiedDate = null;
    }

    /**
     * Normalizes address status to lower-case.
     *
     * @param status status string
     */
    public void setStatus(String status) {
        this.status = status != null ? status.trim().toLowerCase() : null;
    }

    /**
     * Custom builder extensions for {@link AddressV2}.
     */
    public static class AddressV2Builder {
        /**
         * Sets {@code uuid} via alias {@code userUuid}.
         *
         * @param userUuid user UUID string
         * @return builder instance
         */
        public AddressV2Builder userUuid(String userUuid) {
            this.uuid = userUuid;
            return this;
        }

        /**
         * Sets normalized lowercase status.
         *
         * @param status address status
         * @return builder instance
         */
        public AddressV2Builder status(String status) {
            this.status = status != null ? status.trim().toLowerCase() : null;
            return this;
        }

        /**
         * Sets {@code type} and synchronizes {@code addressType}.
         *
         * @param type address type enum
         * @return builder instance
         */
        public AddressV2Builder type(AddressType type) {
            this.type = type;
            this.addressType = type != null ? type.name() : null;
            return this;
        }

        /**
         * Sets {@code addressType} and synchronizes {@code type}.
         *
         * @param addressType address type string
         * @return builder instance
         */
        public AddressV2Builder addressType(String addressType) {
            this.addressType = addressType;
            this.type = addressType != null ? AddressType.fromValue(addressType) : null;
            return this;
        }
    }
}
