package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request payload for verifying whether a citizen identified by Aadhaar exists and
 * is the active Head of Family (HoF) in {@code upyog-family-service}.
 */
@Schema(description = "Request envelope for verifying citizen existence and Head of Family (HoF) status by Aadhaar number")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AadhaarHofCheckRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    @Schema(description = "12-digit UIDAI Aadhaar number of the citizen", example = "123456789012")
    @NotBlank(message = "Aadhaar number is mandatory")
    @JsonProperty("aadhaarNumber")
    private String aadhaarNumber;

    @Schema(description = "Tenant identifier scoping the citizen and family search", example = "pg.citya")
    @JsonProperty("tenantId")
    private String tenantId;
}
