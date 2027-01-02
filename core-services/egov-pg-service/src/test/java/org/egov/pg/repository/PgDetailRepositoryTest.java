package org.egov.pg.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.PgDetail;
import org.egov.pg.models.PgDetailResponse;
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
import java.util.Collections;

import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PgDetailRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private PgDetailRepository repository;
    private RequestInfo requestInfo;

    @Before
    public void setUp() {
        AppProperties appProperties = new AppProperties(AppPropertiesEnvironment.create());
        repository = new PgDetailRepository(restTemplate, appProperties);
        requestInfo = new RequestInfo();
    }

    @Test
    public void getPgDetailByTenantIdReturnsSingleDetail() {
        PgDetail detail = new PgDetail();
        PgDetailResponse response = PgDetailResponse.builder().pgDetail(Collections.singletonList(detail)).build();
        when(restTemplate.postForObject(any(String.class), any(), eq(PgDetailResponse.class))).thenReturn(response);

        PgDetail result = repository.getPgDetailByTenantId(requestInfo, "pb");

        assertSame(detail, result);
    }

    @Test(expected = CustomException.class)
    public void getPgDetailByTenantIdThrowsWhenCountNotOne() {
        PgDetailResponse response = PgDetailResponse.builder().pgDetail(Collections.emptyList()).build();
        when(restTemplate.postForObject(any(String.class), any(), eq(PgDetailResponse.class))).thenReturn(response);

        repository.getPgDetailByTenantId(requestInfo, "pb");
    }

    @Test(expected = ServiceCallException.class)
    public void getPgDetailByTenantIdWrapsHttpClientError() {
        when(restTemplate.postForObject(any(String.class), any(), eq(PgDetailResponse.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
                        null, "{}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        repository.getPgDetailByTenantId(requestInfo, "pb");
    }

    @Test(expected = CustomException.class)
    public void getPgDetailByTenantIdWrapsGenericException() {
        when(restTemplate.postForObject(any(String.class), any(), eq(PgDetailResponse.class)))
                .thenThrow(new RuntimeException("down"));

        repository.getPgDetailByTenantId(requestInfo, "pb");
    }
}