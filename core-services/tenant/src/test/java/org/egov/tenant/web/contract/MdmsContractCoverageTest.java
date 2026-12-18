package org.egov.tenant.web.contract;

import net.minidev.json.JSONArray;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MdmsContractCoverageTest {

    @Test
    void masterDetails_settersGettersAndConstructors() {
        MasterDetails viaBuilder = MasterDetails.builder().name("tenants").filter("f").build();
        assertThat(viaBuilder.getName()).isEqualTo("tenants");
        assertThat(viaBuilder.getFilter()).isEqualTo("f");
        assertThat(viaBuilder.toString()).contains("tenants");

        MasterDetails viaAllArgs = new MasterDetails("a", "b");
        assertThat(viaAllArgs.getName()).isEqualTo("a");

        MasterDetails viaDefaults = new MasterDetails();
        viaDefaults.setName("set-name");
        viaDefaults.setFilter("set-filter");
        assertThat(viaDefaults.getName()).isEqualTo("set-name");
        assertThat(viaDefaults.getFilter()).isEqualTo("set-filter");
    }

    @Test
    void moduleDetails_settersGettersAndConstructors() {
        MasterDetails[] masters = { MasterDetails.builder().name("m").build() };
        ModuleDetails viaBuilder = ModuleDetails.builder().moduleName("tenant").masterDetails(masters).build();
        assertThat(viaBuilder.getModuleName()).isEqualTo("tenant");
        assertThat(viaBuilder.getMasterDetails()).hasSize(1);

        ModuleDetails viaAllArgs = new ModuleDetails(masters, "mod");
        assertThat(viaAllArgs.getModuleName()).isEqualTo("mod");

        ModuleDetails viaDefaults = new ModuleDetails();
        viaDefaults.setModuleName("pb");
        viaDefaults.setMasterDetails(masters);
        assertThat(viaDefaults.getModuleName()).isEqualTo("pb");
        assertThat(viaDefaults.toString()).contains("pb");
    }

    @Test
    void mdmsCriteria_settersGettersAndConstructors() {
        ModuleDetails[] modules = { ModuleDetails.builder().moduleName("tenant").build() };
        MdmsCriteria viaBuilder = MdmsCriteria.builder().tenantId("pb").moduleDetails(modules).build();
        assertThat(viaBuilder.getTenantId()).isEqualTo("pb");

        MdmsCriteria viaAllArgs = new MdmsCriteria("tn", modules);
        assertThat(viaAllArgs.getTenantId()).isEqualTo("tn");

        MdmsCriteria viaDefaults = new MdmsCriteria();
        viaDefaults.setTenantId("default");
        viaDefaults.setModuleDetails(modules);
        assertThat(viaDefaults.getTenantId()).isEqualTo("default");
    }

    @Test
    void requestInfo_settersGettersAndBuilder() {
        RequestInfo viaBuilder = RequestInfo.builder().apiId("a").ver("1").ts(2L).action("act").did("did")
                .key("key").msgId("msg").build();
        assertThat(viaBuilder.getApiId()).isEqualTo("a");
        assertThat(viaBuilder.getVer()).isEqualTo("1");
        assertThat(viaBuilder.getTs()).isEqualTo(2L);
        assertThat(viaBuilder.getAction()).isEqualTo("act");
        assertThat(viaBuilder.getDid()).isEqualTo("did");
        assertThat(viaBuilder.getKey()).isEqualTo("key");
        assertThat(viaBuilder.getMsgId()).isEqualTo("msg");

        RequestInfo viaDefaults = RequestInfo.builder().build();
        viaDefaults.setApiId("set");
        viaDefaults.setVer("v");
        viaDefaults.setTs(3L);
        viaDefaults.setAction("search");
        viaDefaults.setDid("d");
        viaDefaults.setKey("k");
        viaDefaults.setMsgId("m");
        assertThat(viaDefaults.getApiId()).isEqualTo("set");
        assertThat(viaDefaults.getMsgId()).isEqualTo("m");
        User user = User.builder().uuid("u").build();
        viaDefaults.setUserInfo(user);
        assertThat(viaDefaults.getUserInfo().getUuid()).isEqualTo("u");
    }

    @Test
    void mdmsRequestAndResponse_settersGettersAndConstructors() {
        MdmsCriteria criteria = MdmsCriteria.builder().tenantId("pb").build();
        RequestInfo requestInfo = RequestInfo.builder().apiId("tenant").build();

        MdmsRequest viaBuilder = MdmsRequest.builder().mdmsCriteria(criteria).requestInfo(requestInfo).build();
        assertThat(viaBuilder.getMdmsCriteria()).isEqualTo(criteria);

        MdmsRequest viaAllArgs = new MdmsRequest(requestInfo, criteria);
        assertThat(viaAllArgs.getRequestInfo()).isEqualTo(requestInfo);

        MdmsRequest viaDefaults = new MdmsRequest();
        viaDefaults.setMdmsCriteria(criteria);
        viaDefaults.setRequestInfo(requestInfo);
        assertThat(viaDefaults.getMdmsCriteria().getTenantId()).isEqualTo("pb");

        MdmsResponse viaBuilderResponse = MdmsResponse.builder()
                .responseInfo(ResponseInfo.builder().apiId("tenant").build())
                .mdmsRes(Map.of("tenant", Map.of("City", new JSONArray())))
                .build();
        assertThat(viaBuilderResponse.getMdmsRes()).containsKey("tenant");

        MdmsResponse viaAllArgsResponse = new MdmsResponse(
                ResponseInfo.builder().apiId("tenant").build(),
                Map.of("tenant", Map.of("City", new JSONArray())));
        assertThat(viaAllArgsResponse.getResponseInfo().getApiId()).isEqualTo("tenant");

        MdmsResponse viaDefaultsResponse = new MdmsResponse();
        viaDefaultsResponse.setResponseInfo(ResponseInfo.builder().apiId("x").build());
        viaDefaultsResponse.setMdmsRes(Map.of());
        assertThat(viaDefaultsResponse.getResponseInfo().getApiId()).isEqualTo("x");
        assertThat(viaDefaultsResponse.getMdmsRes()).isEmpty();
        assertThat(viaBuilder.toString()).contains("mdmsCriteria");
        assertThat(viaBuilderResponse.toString()).contains("mdmsRes");
        assertThat(viaBuilder.getMdmsCriteria().toString()).contains("pb");
    }
}