package org.egov.access.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import static org.assertj.core.api.Assertions.assertThat;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class ActionRepositoryExtendedTest {

    @Test
    public void getRInfoReturnsPopulatedRequestInfo() {
        RequestInfo info = ActionRepository.getRInfo();
        assertThat(info).returns("apiId", RequestInfo::getApiId);
        assertThat(info.getAuthToken()).isNotBlank();
    }
}