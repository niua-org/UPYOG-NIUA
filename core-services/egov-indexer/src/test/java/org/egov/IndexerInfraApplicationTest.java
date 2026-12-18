package org.egov;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class IndexerInfraApplicationTest {

    @Test
    void restTemplateBeanFactory_returnsClient() {
        IndexerInfraApplication application = new IndexerInfraApplication(mock(Environment.class));

        RestTemplate restTemplate = application.restTemplate();

        assertThat(restTemplate).isNotNull();
    }
}