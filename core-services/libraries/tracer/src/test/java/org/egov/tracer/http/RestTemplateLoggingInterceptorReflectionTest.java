package org.egov.tracer.http;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RestTemplateLoggingInterceptorReflectionTest {

    @Test
    void privateHelpersCoverRemainingBranches() throws Exception {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        RestTemplateLoggingInterceptor interceptor = new RestTemplateLoggingInterceptor(props);

        MockClientHttpRequest jsonRequest =
                new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/x"));
        jsonRequest.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(response.getBody()).thenReturn(null);

        Method logResponse = RestTemplateLoggingInterceptor.class.getDeclaredMethod(
                "logResponse", ClientHttpResponse.class, org.springframework.http.HttpRequest.class);
        logResponse.setAccessible(true);
        logResponse.invoke(interceptor, response, jsonRequest);

        MockClientHttpRequest textRequest =
                new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/y"));
        textRequest.getHeaders().setContentType(MediaType.TEXT_PLAIN);
        logResponse.invoke(interceptor, response, textRequest);

        props.setRestTemplateDetailedLoggingEnabled(false);
        RestTemplateLoggingInterceptor plain = new RestTemplateLoggingInterceptor(props);
        logResponse.invoke(plain, response, jsonRequest);

        Method getBodyString = RestTemplateLoggingInterceptor.class.getDeclaredMethod(
                "getBodyString", ClientHttpResponse.class);
        getBodyString.setAccessible(true);
        assertEquals("<NOT-AVAILABLE>", getBodyString.invoke(interceptor, new Object[] {null}));
    }
}