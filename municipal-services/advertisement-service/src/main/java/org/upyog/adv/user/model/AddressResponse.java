package org.upyog.adv.user.model;

import digit.models.coremodels.user.AddressV2;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;

import java.util.List;

/**
 * Response envelope from {@code egov-user} {@code /address/_create} and {@code /address/_search}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AddressResponse {

    /** Standard UPYOG response metadata. */
    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    /** List of created or matched {@link AddressV2} records. */
    private List<AddressV2> address;
}
