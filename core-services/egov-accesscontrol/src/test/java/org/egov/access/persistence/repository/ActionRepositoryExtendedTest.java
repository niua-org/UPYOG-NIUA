package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.Module;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class ActionRepositoryExtendedTest {

    @Autowired
    private ActionRepository actionRepository;

    @Test
    public void getRInfoReturnsPopulatedRequestInfo() {
        RequestInfo info = ActionRepository.getRInfo();
        assertThat(info.getAuthToken()).isNotBlank();
        assertThat(info.getApiId()).isEqualTo("apiId");
    }

    private static ActionRequest baseRequest() {
        ActionRequest request = new ActionRequest();
        RequestInfo requestInfo = new RequestInfo();
        User user = new User();
        user.setId(1);
        requestInfo.setUserInfo(user);
        request.setRequestInfo(requestInfo);
        request.setTenantId("ap.public");
        return request;
    }
}