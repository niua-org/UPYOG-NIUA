package upyog.web.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;

/**
 * Response DTO for {@code /_backfill/count}, including standard {@link ResponseInfo}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackfillCountResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @JsonProperty("remainingCount")
    private long remainingCount;
}
