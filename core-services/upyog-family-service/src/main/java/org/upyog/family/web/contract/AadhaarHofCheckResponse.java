package org.upyog.family.web.contract;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.response.ResponseInfo;

/**
 * Response payload returning the Head of Family (HoF) evaluation result for a verified Aadhaar citizen.
 */
@Schema(description = "Response envelope containing Head of Family (HoF) verification result")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AadhaarHofCheckResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @Schema(description = "Indicates whether the citizen is the active Head of Family (HoF)", example = "true")
    @JsonProperty("isHof")
    private boolean isHof;

    @Schema(description = "Unique citizen user UUID resolved from egov-user")
    @JsonProperty("userUuid")
    private String userUuid;

    @Schema(description = "Citizen legal name", example = "Ramesh Kumar")
    @JsonProperty("userName")
    private String userName;

    @Schema(description = "Masked Aadhaar number", example = "XXXXXXXX9012")
    @JsonProperty("maskedAadhaar")
    private String maskedAadhaar;

    @Schema(description = "Unique family identifier to which the citizen is mapped as Head", example = "FAM-2026-0001")
    @JsonProperty("familyId")
    private String familyId;

    @Schema(description = "Tenant identifier of the family and citizen", example = "pg.citya")
    @JsonProperty("tenantId")
    private String tenantId;

    @Schema(description = "Informative status message", example = "Citizen is verified as Head of Family")
    @JsonProperty("message")
    private String message;
}
