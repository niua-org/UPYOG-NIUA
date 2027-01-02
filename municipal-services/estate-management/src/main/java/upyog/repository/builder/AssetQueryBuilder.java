package upyog.repository.builder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.config.EstateConfiguration;
import upyog.util.EstateUtil;
import upyog.web.models.AssetSearchCriteria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds parameterized SQL queries for searching estate assets.
 */
@Component
@RequiredArgsConstructor
public class AssetQueryBuilder {

    private final EstateConfiguration estateConfiguration;

    private static final String BASE_SEARCH_QUERY = "SELECT " +
            "asset_id, estate_no, tenant_id, building_name, building_no, ref_asset_no, " +
            "floor, locality_code, locality, total_floor_area, dimension_length, dimension_width, " +
            "rent_rate, name, description, classification, parent_category, category, subcategory, " +
            "department, asset_type, asset_status, asset_allotment_type, asset_allotment_status, " +
            "additional_details, createdby, lastmodifiedby, createdtime, lastmodifiedtime " +
            "FROM ug_em_asset_details";

    /**
     * Builds the search query based on the provided search criteria.
     *
     * @param criteria         the search criteria for filtering assets
     * @param preparedStmtList list to store prepared statement parameters
     * @return the constructed SQL query
     */
    public String getAssetSearchQuery(AssetSearchCriteria criteria, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SEARCH_QUERY);
        List<String> conditions = new ArrayList<>();

        if (criteria != null) {
            if (StringUtils.hasText(criteria.getTenantId())) {
                conditions.add("tenant_id = ?");
                preparedStmtList.add(criteria.getTenantId());
            }

            if (StringUtils.hasText(criteria.getEstateNo())) {
                conditions.add("estate_no = ?");
                preparedStmtList.add(criteria.getEstateNo());
            }

            if (StringUtils.hasText(criteria.getRefAssetNo())) {
                conditions.add("ref_asset_no = ?");
                preparedStmtList.add(criteria.getRefAssetNo());
            }

            if (StringUtils.hasText(criteria.getBuildingName())) {
                conditions.add("building_name ILIKE ?");
                preparedStmtList.add("%" + criteria.getBuildingName() + "%");
            }

            if (!CollectionUtils.isEmpty(criteria.getLocalityCodes())) {
                conditions.add("locality_code IN (" + String.join(", ", Collections.nCopies(criteria.getLocalityCodes().size(), "?")) + ")");
                preparedStmtList.addAll(criteria.getLocalityCodes());
            }

            // Intentional exact IN (...) matching (with comma-separated support) for multi-locality MDMS filtering
            List<String> localities = parseCommaSeparated(criteria.getLocality());
            if (!localities.isEmpty()) {
                conditions.add("locality IN (" + String.join(", ", Collections.nCopies(localities.size(), "?")) + ")");
                preparedStmtList.addAll(localities);
            }

            if (StringUtils.hasText(criteria.getAssetStatus())) {
                conditions.add("asset_status = ?");
                preparedStmtList.add(criteria.getAssetStatus());
            }
        }

        if (!conditions.isEmpty()) {
            query.append(" WHERE ");
            query.append(String.join(" AND ", conditions));
        }

        query.append(" ORDER BY createdtime DESC");

        Integer limit = criteria != null ? criteria.getLimit() : null;
        Integer offset = criteria != null ? criteria.getOffset() : null;
        return EstateUtil.addPaginationWrapper(query.toString(), preparedStmtList, limit, offset, estateConfiguration);
    }

    /**
     * Builds query to search asset by reference asset number.
     *
     * @param refAssetNo       the reference asset number
     * @param tenantId         the tenant ID
     * @param preparedStmtList list to store prepared statement parameters
     * @return the constructed SQL query
     */
    public String getAssetByRefNoQuery(String refAssetNo, String tenantId, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SEARCH_QUERY);
        query.append(" WHERE ref_asset_no = ? AND tenant_id = ?");
        preparedStmtList.add(refAssetNo);
        preparedStmtList.add(tenantId);
        query.append(" ORDER BY createdtime DESC");
        return query.toString();
    }

    /**
     * Splits a comma-separated locality filter into trimmed, distinct non-blank values.
     */
    private List<String> parseCommaSeparated(String raw) {
        if (!StringUtils.hasText(raw)) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }
}
