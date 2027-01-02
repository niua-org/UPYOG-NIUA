package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.wf.web.models.user.UserDetailResponse;
import org.egov.wf.web.models.user.UserSearchRequest;
import org.junit.jupiter.api.Test;

class LegacyModelLineCoverageTest {

    @Test
    void auditDetailsBuilderAndAccessors() {
        AuditDetails details = AuditDetails.builder().createdBy("c").lastModifiedBy("m").createdTime(1L).lastModifiedTime(2L)
                .build();
        assertThat(details.getCreatedBy()).isEqualTo("c");
        details.setLastModifiedTime(3L);
        assertThat(details.getLastModifiedTime()).isEqualTo(3L);
    }

    @Test
    void requestInfoWrapperAndProcessInstanceRequest() {
        RequestInfoWrapper wrapper = new RequestInfoWrapper();
        wrapper.setRequestInfo(RequestInfo.builder().apiId("wf").build());
        assertThat(wrapper.getRequestInfo().getApiId()).isEqualTo("wf");

        ProcessInstanceRequest request = new ProcessInstanceRequest();
        request.setProcessInstances(List.of(ProcessInstance.builder().id("pi-1").build()));
        assertThat(request.getProcessInstances()).hasSize(1);
    }

    @Test
    void processInstanceResponseAddItem() {
        ProcessInstanceResponse response = new ProcessInstanceResponse();
        response.addProceInstanceItem(ProcessInstance.builder().id("pi-2").build());
        assertThat(response.getProcessInstances()).hasSize(1);
    }

    @Test
    void userModels() {
        UserSearchRequest search = new UserSearchRequest();
        search.setUuid(List.of("u1"));
        search.setRoleCodes(List.of("EMPLOYEE"));
        search.setTenantId("pb");
        search.setActive(true);
        search.setUserType("EMPLOYEE");
        search.setUserName("user");
        search.setName("name");
        search.setMobileNumber("9");
        search.setEmailId("e@x.com");
        search.setPageSize(10);
        search.setFuzzyLogic(true);
        assertThat(search.getUuid()).containsExactly("u1");
        assertThat(search.getTenantId()).isEqualTo("pb");

        UserDetailResponse detail = UserDetailResponse.builder().user(new ArrayList<>()).build();
        assertThat(detail.getUser()).isEmpty();
    }

}
