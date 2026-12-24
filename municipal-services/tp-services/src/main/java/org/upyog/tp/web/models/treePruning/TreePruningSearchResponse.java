package org.upyog.tp.web.models.treePruning; // NOSONAR java:S120

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.validation.annotation.Validated;
import org.upyog.tp.web.models.ResponseInfo;

import java.util.List;


/**
 * Response contract wrapping matched Tree Pruning bookings and total count for search endpoints.
 */
@Schema(description = "Store booking details")
@Validated
@SuppressWarnings("java:S120")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class TreePruningSearchResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @JsonProperty("treePruningBookingDetails")
    private List<TreePruningBookingDetail> treePruningBookingDetails;

    private Integer count;
}
