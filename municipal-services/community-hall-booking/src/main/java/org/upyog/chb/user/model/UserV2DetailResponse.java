package org.upyog.chb.user.model;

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
 * Response envelope from {@code egov-user} {@code _search} and {@code v2/_create}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserV2DetailResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    private List<UserV2> user;
}
