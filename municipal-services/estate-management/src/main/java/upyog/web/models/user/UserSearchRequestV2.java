package upyog.web.models.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.request.RequestInfo;

import java.util.Set;

/**
 * Request wrapper for {@code egov-user} user search APIs.
 */
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserSearchRequestV2 {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    @JsonProperty("uuid")
    private Set<String> uuid;

    @JsonProperty("userName")
    private String userName;

    @JsonProperty("mobileNumber")
    private String mobileNumber;

    @JsonProperty("name")
    private String name;

    @JsonProperty("tenantId")
    private String tenantId;

    @JsonProperty("userType")
    private String userType;

    @JsonProperty("active")
    private Boolean active;
}
