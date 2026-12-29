package upyog.web.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.common.contract.response.ResponseInfo;

/**
 * Response DTO for {@code /_backfill} batch execution, including standard {@link ResponseInfo}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackfillResponse {

    @JsonProperty("ResponseInfo")
    private ResponseInfo responseInfo;

    @JsonProperty("processed")
    private int processed;

    @JsonProperty("skipped")
    private int skipped;

    @JsonProperty("failed")
    private int failed;

    @JsonProperty("lastId")
    private String lastId;

    @JsonProperty("remaining")
    private long remaining;
}
