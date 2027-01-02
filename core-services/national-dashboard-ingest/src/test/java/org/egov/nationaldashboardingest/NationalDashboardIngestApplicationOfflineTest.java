package org.egov.nationaldashboardingest;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.test.util.ReflectionTestUtils;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.NoSuchAlgorithmException;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class NationalDashboardIngestApplicationOfflineTest {

    @Test
    void objectMapperBeanHonorsTimezoneAndFeatures() {
        NationalDashboardIngestApplication application = new NationalDashboardIngestApplication();
        ReflectionTestUtils.setField(application, "timeZone", "UTC");
        ObjectMapper mapper = application.objectMapper();
        assertNotNull(mapper);
        assertFalse(mapper.getDeserializationConfig().isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
        assertTrue(mapper.getDeserializationConfig().isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES));
    }

    @Test
    void trustSelfSignedSslConfiguresTrustManagerAndHostnameVerifier() throws Exception {
        SSLContext sslContext = org.mockito.Mockito.mock(SSLContext.class);
        try (var ssl = mockStatic(SSLContext.class)) {
            ssl.when(() -> SSLContext.getInstance("TLS")).thenReturn(sslContext);
            org.mockito.Mockito.doAnswer(invocation -> {
                TrustManager[] trustManagers = invocation.getArgument(1);
                X509TrustManager trustManager = (X509TrustManager) trustManagers[0];
                trustManager.checkClientTrusted(new X509Certificate[0], "RSA");
                trustManager.checkServerTrusted(new X509Certificate[0], "RSA");
                assertEquals(0, trustManager.getAcceptedIssuers().length);
                return null;
            }).when(sslContext).init(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.isNull());
            NationalDashboardIngestApplication.trustSelfSignedSSL();
        }
        assertTrue(javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify("legacy-host", null));
    }

    @Test
    void trustSelfSignedSslLogsWhenTlsUnavailable() {
        try (var sslContext = mockStatic(SSLContext.class)) {
            sslContext.when(() -> SSLContext.getInstance("TLS")).thenThrow(new NoSuchAlgorithmException("test"));
            assertDoesNotThrow(() -> NationalDashboardIngestApplication.trustSelfSignedSSL());
        }
    }

    @Test
    void mainBootstrapsTlsAndStartsSpring() {
        try (var spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.run(NationalDashboardIngestApplication.class, new String[] {}))
                    .thenReturn(null);
            NationalDashboardIngestApplication.main(new String[] {});
            spring.verify(() -> SpringApplication.run(NationalDashboardIngestApplication.class, new String[] {}));
        }
    }

}