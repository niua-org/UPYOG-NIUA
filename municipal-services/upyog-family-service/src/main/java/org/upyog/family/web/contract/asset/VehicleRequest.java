package org.upyog.family.web.contract.asset;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.util.AssetConstants;

/**
 * Request payload envelope for standalone vehicle CRUD operations (create, update, delete/deactivate).
 *
 * <p>Supports passing either a composite {@link UserVehicle} or flat vehicle fields
 * for seamless integration with member editing forms and administrative dashboards.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Schema(description = "Request envelope for standalone vehicle CRUD and lifecycle mutations")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class VehicleRequest {

    /**
     * Standard UPYOG RequestInfo contract envelope.
     */
    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    /**
     * Complete vehicle entity representing the citizen declared vehicle asset.
     */
    @Valid
    @JsonProperty("vehicle")
    private UserVehicle vehicle;

    /**
     * Citizen {@code uuid} owning this vehicle.
     */
    @JsonProperty("userUuid")
    private String userUuid;

    /**
     * Alternate citizen UUID alias.
     */
    @JsonProperty("uuid")
    private String uuid;

    /**
     * Vehicle record primary key identifier (required for update and delete/deactivate operations).
     */
    @JsonProperty("vehicleId")
    private String vehicleId;

    /**
     * Alternate primary key ID alias.
     */
    @JsonProperty("id")
    private String id;

    /**
     * Tenant identifier scoping the vehicle record.
     */
    @JsonProperty("tenantId")
    private String tenantId;

    /**
     * Motor vehicle registration plate number (e.g. DL01AB1234).
     */
    @JsonProperty("vehicleNumber")
    private String vehicleNumber;

    /**
     * Purchase date formatted as {@code YYYY-MM-DD} or epoch millisecond string.
     */
    @JsonProperty("purchaseDate")
    private String purchaseDate;

    /**
     * Flag indicating whether vehicle is verified with national VAHAN registry.
     */
    @JsonProperty("isVerified")
    private Boolean isVerified;

    /**
     * Verification source registry: {@code VAHAN}, {@code TRANSPORT_DEPT}, or {@code MANUAL}.
     */
    @JsonProperty("validationSource")
    private String validationSource;

    /**
     * Foreign key reference to Registration Certificate (RC) document in {@code ug_user_document}.
     */
    @JsonProperty("rcDocId")
    private String rcDocId;

    /**
     * Attached RC proof document contract.
     */
    @Valid
    @JsonProperty("rcDocument")
    private UserDocument rcDocument;

    /**
     * Vehicle classification type (e.g. 2_WHEELER, 4_WHEELER, COMMERCIAL).
     */
    @JsonProperty("vehicleType")
    private String vehicleType;

    /**
     * Vehicle manufacturer and model specification.
     */
    @JsonProperty("makerModel")
    private String makerModel;

    /**
     * Fuel type of the vehicle (e.g. PETROL, DIESEL, ELECTRIC, CNG, HYBRID).
     */
    @JsonProperty("fuelType")
    private String fuelType;

    /**
     * Vehicle classification category (e.g. 2_WHEELER, 4_WHEELER, COMMERCIAL, LMV, HMV).
     */
    @JsonProperty("category")
    private String category;

    /**
     * Lifecycle status override (e.g. {@code ACTIVE} or {@code INACTIVE}).
     */
    @JsonProperty("status")
    private String status;

    /**
     * Dynamic extensible JSON metadata stored as JSONB.
     */
    @JsonProperty("additionalDetails")
    private Object additionalDetails;

    /**
     * Resolves the target citizen {@code userUuid} from available contract properties.
     *
     * @return resolved citizen UUID, or null if unspecified
     */
    public String resolveUserUuid() {
        if (StringUtils.isNotBlank(userUuid)) {
            return userUuid.trim();
        }
        if (StringUtils.isNotBlank(uuid)) {
            return uuid.trim();
        }
        if (vehicle != null && StringUtils.isNotBlank(vehicle.getUserUuid())) {
            return vehicle.getUserUuid().trim();
        }
        return null;
    }

    /**
     * Resolves the target vehicle primary key ID from available contract properties.
     *
     * @return resolved vehicle ID, or null if unspecified
     */
    public String resolveVehicleId() {
        if (StringUtils.isNotBlank(vehicleId)) {
            return vehicleId.trim();
        }
        if (StringUtils.isNotBlank(id)) {
            return id.trim();
        }
        if (vehicle != null && StringUtils.isNotBlank(vehicle.getId())) {
            return vehicle.getId().trim();
        }
        return null;
    }

    /**
     * Resolves and normalizes the composite {@link UserVehicle} entity, merging flat top-level
     * fields into the nested vehicle entity if necessary.
     *
     * @return populated {@link UserVehicle} domain entity
     */
    public UserVehicle resolveVehicle() {
        UserVehicle target = (vehicle != null) ? vehicle : new UserVehicle();

        String resolvedId = resolveVehicleId();
        if (StringUtils.isNotBlank(resolvedId)) {
            target.setId(resolvedId);
        }

        String resolvedUuid = resolveUserUuid();
        if (StringUtils.isNotBlank(resolvedUuid)) {
            target.setUserUuid(resolvedUuid);
        }

        applyVehicleFieldOverrides(target);
        return target;
    }

    private void applyVehicleFieldOverrides(UserVehicle target) {
        overlayIfBlank(tenantId, target.getTenantId(), target::setTenantId);
        overlayIfBlank(vehicleNumber, target.getVehicleNumber(), target::setVehicleNumber);
        overlayIfBlank(purchaseDate, target.getPurchaseDate(), target::setPurchaseDate);
        overlayIfBlank(validationSource, target.getValidationSource(), target::setValidationSource);
        overlayIfBlank(rcDocId, target.getRcDocId(), target::setRcDocId);
        overlayIfBlank(vehicleType, target.getVehicleType(), target::setVehicleType);
        overlayIfBlank(makerModel, target.getMakerModel(), target::setMakerModel);
        overlayIfBlank(fuelType, target.getFuelType(), target::setFuelType);
        overlayIfBlank(category, target.getCategory(), target::setCategory);
        if (isVerified != null && target.getIsVerified() == null) {
            target.setIsVerified(isVerified);
        }
        if (rcDocument != null && target.getRcDocument() == null) {
            target.setRcDocument(rcDocument);
        }
        if (StringUtils.isNotBlank(status)) {
            target.setStatus(status.trim().toUpperCase());
        } else if (StringUtils.isBlank(target.getStatus())) {
            target.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        if (additionalDetails != null && target.getAdditionalDetails() == null) {
            target.setAdditionalDetails(additionalDetails);
        }
    }

    private void overlayIfBlank(String source, String current, java.util.function.Consumer<String> setter) {
        if (StringUtils.isNotBlank(source) && StringUtils.isBlank(current)) {
            setter.accept(source.trim());
        }
    }
}
