package org.egov.access.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionContainer;
import org.egov.access.domain.model.RoleAction;
import org.egov.access.util.Utils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static java.util.Objects.isNull;

/**
 * Mdms repository for the access-control (org.egov.access.persistence.repository).
 */
@Repository
@Slf4j
public class MdmsRepository {

    private final ObjectMapper objectMapper;

    private final RestTemplate restTemplate;

    private final String url;

    private final String roleActionModule;

    private final String actionModule;

    private final String roleActionMaster;

    private final String actionMaster;

    private final String actionFilter;

    public MdmsRepository(ObjectMapper objectMapper, RestTemplate restTemplate,
            @Value("${egov.mdms.host}${egov.mdms.path}") String url,
            @Value("${mdms.roleactionmodule.name}") String roleActionModule,
            @Value("${mdms.actionstestmodule.name}") String actionModule,
            @Value("${mdms.roleactionmaster.names}") String roleActionMaster,
            @Value("${mdms.actiontestmaster.names}") String actionMaster,
            @Value("${action.master.mdms.filter}") String actionFilter) {
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplate;
        this.url = url;
        this.roleActionModule = roleActionModule;
        this.actionModule = actionModule;
        this.roleActionMaster = roleActionMaster;
        this.actionMaster = actionMaster;
        this.actionFilter = actionFilter;
    }

    /**
     * Returns a map of role to URIs authorized.
     */
    @Cacheable(value = "roleActions", sync = true)
    public Map<String, ActionContainer> fetchRoleActionData(String tenantId) {
        List<ModuleDetail> moduleDetail = new ArrayList<>();
        RequestInfo requestInfo = new RequestInfo();

        MasterDetail actionsMasterDetail =
                MasterDetail.builder().name(actionMaster).filter(actionFilter).build();
        moduleDetail.add(ModuleDetail.builder().moduleName(actionModule).masterDetails(Collections.singletonList(
                actionsMasterDetail)).build());

        MasterDetail roleActionsMasterDetail = MasterDetail.builder().name(roleActionMaster).build();
        moduleDetail.add(ModuleDetail.builder().moduleName(roleActionModule).masterDetails(Collections.singletonList(
                roleActionsMasterDetail)).build());

        MdmsCriteria mc = new MdmsCriteria();
        mc.setTenantId(tenantId);
        mc.setModuleDetails(moduleDetail);

        MdmsCriteriaReq mcq = new MdmsCriteriaReq();
        mcq.setRequestInfo(requestInfo);
        mcq.setMdmsCriteria(mc);

        @SuppressWarnings("unchecked")
        Map<String, Object> mdmsResponse = restTemplate.postForObject(url, mcq, Map.class);
        if (mdmsResponse == null) {
            throw new CustomException("DATA_NOT_AVAILABLE", "Data not available for this tenant");
        }
        @SuppressWarnings("unchecked")
        Map<String, Map<String, List<Object>>> response =
                (Map<String, Map<String, List<Object>>>) mdmsResponse.get("MdmsRes");

        if (isNull(response) || isNull(response.get(roleActionModule))
                || isNull(response.get(roleActionModule).get(roleActionMaster))
                || isNull(response.get(actionModule)) || isNull(response.get(actionModule).get(actionMaster))) {
            throw new CustomException("DATA_NOT_AVAILABLE", "Data not available for this tenant");
        }

        return transformMdmsResponse(response);
    }

    private Map<String, ActionContainer> transformMdmsResponse(Map<String, Map<String, List<Object>>> rawResponse) {
        RoleAction[] roleActions = objectMapper.convertValue(rawResponse.get(roleActionModule).get(
                roleActionMaster), RoleAction[].class);
        Action[] actions = objectMapper.convertValue(rawResponse.get(actionModule).get(
                actionMaster), Action[].class);

        Map<Long, List<Action>> actionMap =
                Arrays.stream(actions).collect(Collectors.groupingBy(Action::getId));

        Map<String, ActionContainer> finalMap = new HashMap<>();

        for (RoleAction roleAction : roleActions) {
            addRoleActionUrl(finalMap, actionMap, roleAction);
        }

        return finalMap;
    }

    private void addRoleActionUrl(Map<String, ActionContainer> finalMap, Map<Long, List<Action>> actionMap,
            RoleAction roleAction) {
        if (!actionMap.containsKey(roleAction.getActionId())) {
            return;
        }
        String actionUrl = actionMap.get(roleAction.getActionId()).get(0).getUrl();
        ActionContainer container = finalMap.computeIfAbsent(roleAction.getRoleCode(), key -> new ActionContainer());
        if (Utils.isRegexUri(actionUrl)) {
            container.getRegexUris().add(actionUrl);
        } else {
            container.getUris().add(actionUrl);
        }
    }

}