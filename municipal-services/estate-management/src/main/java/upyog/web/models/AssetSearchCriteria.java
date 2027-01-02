package upyog.web.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Search criteria for querying estate assets.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssetSearchCriteria {
    private String tenantId;
    private String estateNo;
    private String refAssetNo;
    private String buildingName;
    private String locality;
    private List<String> localityCodes;
    private String assetStatus;
    private Integer limit;
    private Integer offset;
}
