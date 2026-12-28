package upyog.web.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

/**
 * Search criteria for querying estate allotments.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString(of = {"tenantId", "assetNo", "allotmentNo", "status", "limit", "offset"})
public class AllotmentSearchCriteria {

    private String allotmentId;
    private String assetNo;
    private String allotmentNo;
    private String alloteeName;
    private String status;
    private String tenantId;
    private String userUuid;
    private List<String> userUuids;
    private String mobileNumber;
    private String createdBy;
    private List<String> localityCodes;
    private String locality;
    private Integer limit;
    private Integer offset;
}
