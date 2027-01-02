package org.egov.pg.repository;

import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.ReceiptReq;
import org.egov.pg.models.ReceiptRes;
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
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class CollectionsRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private CollectionsRepository repository;
    private ReceiptReq receiptReq;
    private ReceiptRes receiptRes;

    @Before
    public void setUp() {
        AppProperties appProperties = new AppProperties(AppPropertiesEnvironment.create());
        repository = new CollectionsRepository(restTemplate, appProperties);
        receiptReq = new ReceiptReq();
        receiptRes = new ReceiptRes();
    }

    @Test
    public void generateReceiptCallsCreatePath() {
        when(restTemplate.postForObject(any(String.class), eq(receiptReq), eq(ReceiptRes.class))).thenReturn(receiptRes);

        ReceiptRes result = repository.generateReceipt(receiptReq);

        assertSame(receiptRes, result);
        verify(restTemplate).postForObject(contains("receipts/_create"), eq(receiptReq), eq(ReceiptRes.class));
    }

    @Test
    public void validateReceiptCallsValidatePath() {
        when(restTemplate.postForObject(any(String.class), eq(receiptReq), eq(ReceiptRes.class))).thenReturn(receiptRes);

        ReceiptRes result = repository.validateReceipt(receiptReq);

        assertSame(receiptRes, result);
        verify(restTemplate).postForObject(contains("receipts/_validate"), eq(receiptReq), eq(ReceiptRes.class));
    }

    @Test(expected = ServiceCallException.class)
    public void fetchReceiptWrapsHttpClientError() {
        when(restTemplate.postForObject(any(String.class), any(), eq(ReceiptRes.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
                        null, "{}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        repository.generateReceipt(receiptReq);
    }

    @Test(expected = CustomException.class)
    public void fetchReceiptWrapsGenericException() {
        when(restTemplate.postForObject(any(String.class), any(), eq(ReceiptRes.class)))
                .thenThrow(new RuntimeException("down"));

        repository.validateReceipt(receiptReq);
    }
}