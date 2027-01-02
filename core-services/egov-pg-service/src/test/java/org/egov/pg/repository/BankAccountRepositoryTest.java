package org.egov.pg.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.AppPropertiesEnvironment;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.BankAccount;
import org.egov.pg.models.BankAccountResponse;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class BankAccountRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private BankAccountRepository repository;
    private AppProperties appProperties;
    private RequestInfo requestInfo;

    @Before
    public void setUp() {
        appProperties = new AppProperties(AppPropertiesEnvironment.create());
        repository = new BankAccountRepository(restTemplate, appProperties);
        requestInfo = new RequestInfo();
    }

    @Test
    public void getBankAccountsByIdReturnsSingleAccount() {
        BankAccount account = new BankAccount();
        BankAccountResponse response = new BankAccountResponse();
        response.setBankAccounts(Collections.singletonList(account));
        when(restTemplate.postForObject(any(String.class), any(), eq(BankAccountResponse.class))).thenReturn(response);

        BankAccount result = repository.getBankAccountsById(requestInfo, "pb");

        assertSame(account, result);
        ArgumentCaptor<String> uriCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate).postForObject(uriCaptor.capture(), any(), eq(BankAccountResponse.class));
        String uri = uriCaptor.getValue();
        assertEquals(true, uri.contains("tenantId=pb"));
    }

    @Test(expected = CustomException.class)
    public void getBankAccountsByIdThrowsWhenCountNotOne() {
        BankAccountResponse response = new BankAccountResponse();
        response.setBankAccounts(Collections.emptyList());
        when(restTemplate.postForObject(any(String.class), any(), eq(BankAccountResponse.class))).thenReturn(response);

        repository.getBankAccountsById(requestInfo, "pb");
    }

    @Test(expected = ServiceCallException.class)
    public void getBankAccountsByIdWrapsHttpClientError() {
        when(restTemplate.postForObject(any(String.class), any(), eq(BankAccountResponse.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
                        null, "{\"error\":\"x\"}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        repository.getBankAccountsById(requestInfo, "pb");
    }

    @Test(expected = CustomException.class)
    public void getBankAccountsByIdWrapsGenericException() {
        when(restTemplate.postForObject(any(String.class), any(), eq(BankAccountResponse.class)))
                .thenThrow(new RuntimeException("down"));

        repository.getBankAccountsById(requestInfo, "pb");
    }
}