package org.egov.pg.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.IdGenerationResponse;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class IdGenRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private IdGenRepository idGenRepository;
    private RequestInfo requestInfo;

    @Before
    public void setUp() {
        AppProperties appProperties = new AppProperties(AppPropertiesEnvironment.create());
        idGenRepository = new IdGenRepository(restTemplate, appProperties);
        requestInfo = new RequestInfo();
    }

    @Test
    public void getIdDelegatesToRestTemplate() {
        IdGenerationResponse response = new IdGenerationResponse();
        when(restTemplate.postForObject(any(String.class), any(), eq(IdGenerationResponse.class))).thenReturn(response);

        IdGenerationResponse result = idGenRepository.getId(requestInfo, "pb", "pg.txnid", "FMT", 1);

        assertSame(response, result);
    }

    @Test(expected = ServiceCallException.class)
    public void getIdWrapsHttpClientError() {
        when(restTemplate.postForObject(any(String.class), any(), eq(IdGenerationResponse.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
                        null, "{}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        idGenRepository.getId(requestInfo, "pb", "pg.txnid", "FMT", 1);
    }

    @Test(expected = CustomException.class)
    public void getIdWrapsGenericException() {
        when(restTemplate.postForObject(any(String.class), any(), eq(IdGenerationResponse.class)))
                .thenThrow(new RuntimeException("down"));

        idGenRepository.getId(requestInfo, "pb", "pg.txnid", "FMT", 1);
    }
}