package org.egov;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class EgovTenantApplicationUnitTest {

    @Test
    void jacksonConverter_configuresMapper() {
        EgovTenantApplication application = new EgovTenantApplication();
        MappingJackson2HttpMessageConverter converter = application.jacksonConverter();
        assertThat(converter.getObjectMapper().isEnabled(
                com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();
        assertThat(converter.getSupportedMediaTypes()).isNotEmpty();
    }

    @Test
    void webMvcConfigurer_setsJsonDefault() {
        EgovTenantApplication application = new EgovTenantApplication();
        WebMvcConfigurer configurer = application.webMvcConfigurer();
        ContentNegotiationConfigurer negotiationConfigurer = mock(ContentNegotiationConfigurer.class);
        configurer.configureContentNegotiation(negotiationConfigurer);
        org.mockito.Mockito.verify(negotiationConfigurer)
                .defaultContentType(org.springframework.http.MediaType.APPLICATION_JSON);
    }

    @Test
    void main_startsSpringApplication() {
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
            spring.when(() -> SpringApplication.run(EgovTenantApplication.class, new String[] { "arg" }))
                    .thenReturn(context);
            EgovTenantApplication.main(new String[] { "arg" });
            spring.verify(() -> SpringApplication.run(EgovTenantApplication.class, new String[] { "arg" }));
        }
    }
}