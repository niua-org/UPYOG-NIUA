package org.egov.ptr.user.model;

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
 * Response envelope from egov-user address creation and search, containing response metadata
 * and the returned address records.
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

    /** Created or matched address records. */
    private List<AddressV2> address;
}
