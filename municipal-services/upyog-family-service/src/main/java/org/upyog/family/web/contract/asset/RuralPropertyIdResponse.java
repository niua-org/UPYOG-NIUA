package org.upyog.family.web.contract.asset;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.egov.common.contract.response.ResponseInfo;

/**
 * Response contract returning a generated Rural Property ID ({@code PG-RPT-000000}).
 */
@Schema(description = "Response envelope containing a generated Rural Property ID")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class RuralPropertyIdResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @JsonProperty("ruralPropertyId")
    private String ruralPropertyId;

    @JsonProperty("propertyId")
    private String propertyId;
}
