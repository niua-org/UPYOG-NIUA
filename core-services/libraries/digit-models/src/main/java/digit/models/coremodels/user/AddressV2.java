package digit.models.coremodels.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import digit.models.coremodels.user.enums.AddressType;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;

import java.util.Date;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@EqualsAndHashCode(of = {"id"})
public class AddressV2 {
    private String pinCode;
    private String city;
    private String address;
    private AddressType type;
    private Long id;
    private String tenantId;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Long userId;

    @JsonProperty("uuid")
    private String uuid;

    private String addressType;
    private Long LastModifiedBy;
    private Date LastModifiedDate;
    // Adding new fields in Address model for profile update as part of V2 api
    private String address2;
    private String houseNumber;
    private String houseName;
    private String streetName;
    private String landmark;
    private String locality;
    private String ward;
    private Long version;
    private Double latitude;
    private Double longitude;
    @JsonProperty("filestoreId")
    private String filestoreId;
    private String status;

    /**
     * Extensible non-PII JSON object ({@link Map}) metadata associated with this address
     * (stored unencrypted as JSONB in {@code additional_info}).
     */
    private Object additionalInfo;

    @JsonProperty("addressProof")
    public void setAddressProof(Object proof) {
        if (proof == null) return;
        if (proof instanceof String) {
            this.filestoreId = (String) proof;
        } else if (proof instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) proof;
            if (map.containsKey("filestoreId")) {
                this.filestoreId = String.valueOf(map.get("filestoreId"));
            } else if (map.containsKey("fileStoreId")) {
                this.filestoreId = String.valueOf(map.get("fileStoreId"));
            }
        }
    }

    @JsonProperty("addressProofFileStoreId")
    public void setAddressProofFileStoreId(String fileStoreId) {
        if (StringUtils.isNotBlank(fileStoreId)) {
            this.filestoreId = fileStoreId;
        }
    }

    @JsonProperty("filestoreId")
    public void setFilestoreId(String filestoreId) {
        this.filestoreId = filestoreId;
    }

    @JsonProperty("fileStoreId")
    public void setFileStoreId(String fileStoreId) {
        if (StringUtils.isNotBlank(fileStoreId)) {
            this.filestoreId = fileStoreId;
        }
    }

    @JsonProperty("documents")
    public void setAddressDocuments(List<?> docs) {
        if (docs != null && !docs.isEmpty()) {
            Object first = docs.get(0);
            if (first instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) first;
                if (map.containsKey("filestoreId")) {
                    this.filestoreId = String.valueOf(map.get("filestoreId"));
                } else if (map.containsKey("fileStoreId")) {
                    this.filestoreId = String.valueOf(map.get("fileStoreId"));
                }
            } else if (first instanceof String) {
                this.filestoreId = (String) first;
            }
        }
    }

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
     * @throws CustomException if {@code additionalInfo} is non-null and not a JSON object ({@link Map})
     */
    public void validateAdditionalInfo() {
        validateAdditionalInfo(this.additionalInfo);
    }

    /**
     * Validates that {@code additionalInfo} (when non-null) is a JSON object ({@link Map}).
     *
     * @param additionalInfo the metadata object to validate
     * @throws CustomException if validation fails
     */
    public static void validateAdditionalInfo(Object additionalInfo) {
        if (additionalInfo == null) {
            return;
        }
        if (!(additionalInfo instanceof Map<?, ?>)) {
            throw new CustomException("INVALID_ADDITIONAL_INFO", "additionalInfo must be a JSON object");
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
     * Sets the {@link AddressType} enum and synchronizes string field.
     *
     * @param type address type enum
     */
    public void setType(AddressType type) {
        this.type = type;
        if (type != null) {
            this.addressType = type.name();
        }
    }

    /**
     * Sets address type by string name and synchronizes enum.
     *
     * @param addressType address type string
     */
    public void setAddressType(String addressType) {
        this.addressType = addressType;
        if (this.type == null && addressType != null) {
            this.type = AddressType.fromValue(addressType);
        }
    }

    /**
     * Returns the {@link AddressType} enum, resolving from string if needed.
     *
     * @return address type enum
     */
    public AddressType getType() {
        if (this.type == null && this.addressType != null) {
            this.type = AddressType.fromValue(this.addressType);
        }
        return this.type;
    }

    /**
     * Returns the address type string name.
     *
     * @return address type string name
     */
    public String getAddressType() {
        if (this.addressType == null && this.type != null) {
            this.addressType = this.type.name();
        }
        return this.addressType;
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
    }
}
