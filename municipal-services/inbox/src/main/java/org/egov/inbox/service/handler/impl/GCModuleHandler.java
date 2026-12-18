package org.egov.inbox.service.handler.impl;

import lombok.extern.slf4j.Slf4j;
import org.egov.inbox.service.GCInboxFilterService;
import org.egov.inbox.service.handler.InboxContext;
import org.egov.inbox.service.handler.ModuleInboxHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.util.CollectionUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.egov.inbox.util.GarbageConstants.*;

/**
 * Handler implementation for the Garbage Collection module inbox.
 *
 * <p>This handler is responsible for:
 * <ul>
 *     <li>Identifying whether the requested module is Garbage Collection.</li>
 *     <li>Fetching application IDs based on the inbox search criteria.</li>
 *     <li>Fetching the total application count for pagination.</li>
 *     <li>Providing module-specific search parameter configuration.</li>
 * </ul>
 */
@Slf4j
@Service
public class GCModuleHandler implements ModuleInboxHandler {

    @Autowired
    private GCInboxFilterService gcService;

    /**
     * Checks if this handler supports the given module name.
     *
     * @param moduleName The name of the module to check.
     * @return true if the module name matches "garbage-service", false otherwise.
     */
    @Override
    public boolean supports(String moduleName) {
        return GARBAGE_SERVICE.equals(moduleName);
    }

    /**
     * Fetches application IDs for the Garbage Service module based on the provided context.
     * This method retrieves application numbers from the searcher and updates the context
     * with the retrieved IDs.
     *
     * @param ctx The InboxContext containing the search criteria and other details.
     */
    @Override
    public void fetchApplicationIds(InboxContext ctx) {
        List<String> ids = gcService.fetchApplicationNumbersFromSearcher(
                ctx.getCriteria(), ctx.getStatusIdNameMap(), ctx.getRequestInfo());
        if (CollectionUtils.isEmpty(ids)) {
            ctx.setSearchResultEmpty(true);
            return;
        }
        ctx.getCriteria().getModuleSearchCriteria().put(GC_APPLICATION_NUMBER_PARAM, ids);
        ctx.addBusinessKeys(ids);
        ctx.getCriteria().getModuleSearchCriteria().remove(STATUS_PARAM);
        if (ctx.getCriteria().getModuleSearchCriteria().containsKey(APPLICATION_STATUS)) {
            ctx.getCriteria().getModuleSearchCriteria().put(
                    STATUS_PARAM,
                    ctx.getCriteria().getModuleSearchCriteria().get(APPLICATION_STATUS));
        }
    }

    /**
     * Fetches total application count from searcher.
     *
     * @param ctx inbox context
     * @return total application count
     */
    @Override
    public int fetchCount(InboxContext ctx) {
        return gcService.fetchApplicationCountFromSearcher(
                ctx.getCriteria(), ctx.getStatusIdNameMap(), ctx.getRequestInfo());
    }

    /**
     * Returns the parameter key used for application IDs in the Garbage Service module.
     *
     * @return The parameter key for application IDs.
     */
    @Override
    public String getApplicationIdParamKey() {
        return GC_APPLICATION_NUMBER_PARAM;
    }

    /**
     * Indexes each application by its application number and by the connection-log
     * request that is still in progress. A closed disconnect or reconnect keeps its
     * own process instance, and mapping that request number would show it again as
     * a separate inbox row for the same application.
     */
    @Override
    public Map<String, Object> buildBusinessMap(JSONArray businessObjects, String businessIdParam) {
        Map<String, Object> businessMap = new LinkedHashMap<>();
        if (businessObjects == null) {
            return businessMap;
        }
        for (int i = 0; i < businessObjects.length(); i++) {
            JSONObject application = businessObjects.optJSONObject(i);
            if (application == null) {
                continue;
            }
            if (!application.isNull(businessIdParam)) {
                businessMap.put(String.valueOf(application.get(businessIdParam)), application);
            }
            String openRequestNo = openRequestNo(application);
            if (openRequestNo != null) {
                businessMap.put(openRequestNo, application);
            }
        }
        return businessMap;
    }

    /**
     * Returns the connection-log request number that is still INITIATED.
     */
    private String openRequestNo(JSONObject application) {
        JSONArray logs = application.optJSONArray(CONNECTION_LOGS);
        if (logs == null) {
            return null;
        }
        for (int j = 0; j < logs.length(); j++) {
            JSONObject log = logs.optJSONObject(j);
            if (log == null || log.isNull(REQUEST_NO) || !LOG_STATUS_INITIATED.equalsIgnoreCase(log.optString(LOG_STATUS))) {
                continue;
            }
            return log.getString(REQUEST_NO);
        }
        return null;
    }

    /**
     * Returns a list of parameters to be removed from the search criteria.
     *
     * @return A list of parameter keys to be removed.
     */
    @Override
    public List<String> paramsToRemove() {
        return List.of(APPLICATION_STATUS, LOCALITY_PARAM, OFFSET_PARAM);
    }
}
