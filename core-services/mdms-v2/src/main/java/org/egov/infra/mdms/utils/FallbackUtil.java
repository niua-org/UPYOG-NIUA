package org.egov.infra.mdms.utils;

import net.minidev.json.JSONArray;
import org.egov.infra.mdms.model.Mdms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.egov.infra.mdms.utils.MDMSConstants.DOT_SEPARATOR;

public class FallbackUtil {

    private FallbackUtil() {}

    public static List<String> getSubTenantListForFallBack(String tenantId) {
        List<String> subTenantList = new ArrayList<>();

        subTenantList.add(tenantId);

        while(tenantId.contains(DOT_SEPARATOR)){
            tenantId = tenantId.substring(0, tenantId.lastIndexOf(DOT_SEPARATOR));
            subTenantList.add(tenantId);
        }

        return subTenantList;
    }

    public static Map<String, JSONArray> backTrackTenantMasterDataMap(Map<String, Map<String, JSONArray>> tenantMasterMap, String tenantId) {
        List<String> subTenantListForFallback = FallbackUtil.getSubTenantListForFallBack(tenantId);
        Map<String, JSONArray> masterDataPostFallBack = new HashMap<>();
        for (String subTenant : subTenantListForFallback) {
            if(tenantMasterMap.containsKey(subTenant)) {
                for (Map.Entry<String, JSONArray> entry : tenantMasterMap.get(subTenant).entrySet()) {
                    masterDataPostFallBack.computeIfAbsent(entry.getKey(), key -> entry.getValue());
                }
            }
        }

        return masterDataPostFallBack;
    }

    public static List<Mdms> backTrackTenantMasterDataList(List<Mdms> masterDataList, String tenantId) {
        List<Mdms> masterDataListAfterFallback = new ArrayList<>();
        List<String> subTenantListForFallback = FallbackUtil.getSubTenantListForFallBack(tenantId);

        Map<String, List<Mdms>> schemaMasterMap = masterDataList.parallelStream().collect(Collectors.groupingBy(Mdms::getSchemaCode));

        Map<String, Map<String, List<Mdms>>> schemaGroupedTenantMasterMap = new HashMap<>();
        for (Map.Entry<String, List<Mdms>> schemaEntry : schemaMasterMap.entrySet()) {
            Map<String, List<Mdms>> tenantMasterMap = schemaEntry.getValue().stream()
                    .collect(Collectors.groupingBy(Mdms::getTenantId));
            schemaGroupedTenantMasterMap.put(schemaEntry.getKey(), tenantMasterMap);
        }

        for (Map.Entry<String, Map<String, List<Mdms>>> schemaEntry : schemaGroupedTenantMasterMap.entrySet()) {
            Map<String, List<Mdms>> tenantMasterMap = schemaEntry.getValue();

            for (String subTenant : subTenantListForFallback) {
                if (tenantMasterMap.containsKey(subTenant)) {
                    masterDataListAfterFallback.addAll(tenantMasterMap.get(subTenant));
                }
            }
        }

        return masterDataListAfterFallback;
    }
}