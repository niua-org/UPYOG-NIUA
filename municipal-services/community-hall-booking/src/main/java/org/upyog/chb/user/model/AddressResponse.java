package org.upyog.chb.user.model;

import digit.models.coremodels.user.AddressV2;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.response.ResponseInfo;

import java.util.List;

/**
 * Response envelope from {@code egov-user} {@code /address/_create} and {@code /address/_search}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    private List<AddressV2> address;
}
