package org.upyog.family.web.contract.asset;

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
 * Request envelope for generating a unique sequential Rural Property ID ({@code PG-RPT-000000}).
 */
@Schema(description = "Request envelope for generating a unique Rural Property ID")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class RuralPropertyIdRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    @NotBlank(message = "tenantId is mandatory for generating Rural Property ID")
    @JsonProperty("tenantId")
    private String tenantId;
}
