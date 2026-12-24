package org.egov.access;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

public class EgovAccesscontrolApplicationBeansTest {

    @Test
    public void beanFactoriesConfigureJsonCacheAndNegotiation() {
        EgovAccesscontrolApplication app = new EgovAccesscontrolApplication();
        ReflectionTestUtils.setField(app, "timeZone", "UTC");
        ReflectionTestUtils.setField(app, "roleActionExpiry", 10);
        ReflectionTestUtils.invokeMethod(app, "initialize");

        MappingJackson2HttpMessageConverter converter = app.jacksonConverter();
        assertThat(converter.getObjectMapper()).isNotNull();
        ObjectMapper objectMapper = app.getObjectMapper();
        assertThat(objectMapper).isNotNull();

        CacheManager cacheManager = app.cacheManager();
        assertThat(cacheManager.getCacheNames()).contains("roleActions");

        var configurer = app.webMvcConfigurer();
        ContentNegotiationConfigurer negotiationConfigurer = mock(ContentNegotiationConfigurer.class);
        configurer.configureContentNegotiation(negotiationConfigurer);
        verify(negotiationConfigurer).defaultContentType(MediaType.APPLICATION_JSON);
    }

    @Test
    public void mainBootstrapsApplication() {
        try (var spring = mockStatic(SpringApplication.class)) {
            EgovAccesscontrolApplication.main(new String[] {});
            spring.verify(() -> SpringApplication.run(EgovAccesscontrolApplication.class, new String[] {}));
        }
    }
}