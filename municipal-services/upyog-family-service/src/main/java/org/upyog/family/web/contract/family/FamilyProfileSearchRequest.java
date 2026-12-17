package org.upyog.family.web.contract.family;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.egov.common.contract.request.RequestInfo;

/**
 * Request payload for searching complete family unit details and member demographics/assets.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Schema(description = "Request payload for searching complete family profile and member details")
public class FamilyProfileSearchRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    @NotBlank(message = "familyId is mandatory")
    @JsonProperty("familyId")
    @Schema(description = "Unique family identifier", example = "FAM-2026-0001")
    private String familyId;

    @JsonProperty("tenantId")
    @Schema(description = "Optional tenant identifier scoping the family lookup", example = "pg.citya")
    private String tenantId;
}
