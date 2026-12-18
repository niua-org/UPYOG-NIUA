package org.egov.tenant.web.contract;

import net.minidev.json.JSONArray;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContractTypesTest {

    @Test
    void mdmsAndRequestContracts_areReachable() {
        MasterDetails master = MasterDetails.builder().name("tenants").filter("[?(@.code)]").build();
        ModuleDetails module = ModuleDetails.builder().moduleName("tenant").masterDetails(new MasterDetails[] { master })
                .build();
        MdmsCriteria criteria = MdmsCriteria.builder().tenantId("pb").moduleDetails(new ModuleDetails[] { module })
                .build();
        org.egov.tenant.web.contract.RequestInfo mdmsReqInfo = org.egov.tenant.web.contract.RequestInfo.builder()
                .apiId("tenant").ver("1.0").ts(1L).action("search").did("did").key("key").msgId("msg").build();
        MdmsRequest mdmsRequest = MdmsRequest.builder().mdmsCriteria(criteria).requestInfo(mdmsReqInfo).build();

        MdmsResponse mdmsResponse = MdmsResponse.builder()
                .responseInfo(ResponseInfo.builder().apiId("tenant").build())
                .mdmsRes(Map.of("tenant", Map.of("City", new JSONArray())))
                .build();

        CreateTenantRequest createTenantRequest = new CreateTenantRequest(
                RequestInfo.builder().apiId("tenant").build(), Tenant.builder().code("pb").build());
        SearchTenantRequest searchTenantRequest = new SearchTenantRequest(RequestInfo.builder().apiId("tenant").build());
        TenantRequest tenantRequest = new TenantRequest(RequestInfo.builder().apiId("tenant").build(),
                Tenant.builder().code("pb").build());

        assertThat(mdmsRequest.getMdmsCriteria().getTenantId()).isEqualTo("pb");
        assertThat(mdmsRequest.getRequestInfo().getDid()).isEqualTo("did");
        assertThat(mdmsResponse.getMdmsRes()).containsKey("tenant");
        assertThat(createTenantRequest.getTenant().getCode()).isEqualTo("pb");
        assertThat(searchTenantRequest.getRequestInfo().getApiId()).isEqualTo("tenant");
        assertThat(tenantRequest.getTenant().getCode()).isEqualTo("pb");
        assertThat(new MdmsResponse().getMdmsRes()).isNull();
    }
}