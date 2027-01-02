package upyog.web.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;

/**
 * Response DTO for allotment count queries, including standard {@link ResponseInfo}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CountResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @JsonProperty("count")
    private long count;
}
