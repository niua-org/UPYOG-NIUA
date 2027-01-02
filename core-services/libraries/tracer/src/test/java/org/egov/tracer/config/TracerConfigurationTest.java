package org.egov.tracer.config;

import feign.Logger;
import feign.RequestInterceptor;
import io.opentracing.Tracer;
import io.opentracing.noop.NoopTracerFactory;
import org.egov.tracer.http.FeignTracingRequestInterceptor;
import org.egov.tracer.http.TracerFeignLogger;
import org.egov.tracer.http.filters.TracerFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;

class TracerConfigurationTest {

    @Test
    void beanFactoryMethodsProduceExpectedTypes() {
        TracerConfiguration configuration = new TracerConfiguration();
        TracerProperties properties = new TracerProperties();
        MockEnvironment environment = new MockEnvironment();

        ObjectMapperFactory objectMapperFactory = configuration.objectMapperFactory(properties, environment);
        assertNotNull(objectMapperFactory.getObjectMapper());

        RestTemplate restTemplate = configuration.logAwareRestTemplate(properties);
        assertEquals(1, restTemplate.getInterceptors().size());

        FilterRegistrationBean<TracerFilter> filterRegistration =
                configuration.tracerFilter(objectMapperFactory, properties);
        assertEquals("TracerFilter", filterRegistration.getFilterName());
        assertEquals(1, filterRegistration.getOrder());
        assertTrue(filterRegistration.getFilter() instanceof TracerFilter);

        RequestInterceptor feignInterceptor = configuration.feignTracingRequestInterceptor(properties);
        assertInstanceOf(FeignTracingRequestInterceptor.class, feignInterceptor);

        Logger feignLogger = configuration.tracerFeignLogger(properties);
        assertInstanceOf(TracerFeignLogger.class, feignLogger);
        assertEquals(Logger.Level.FULL, configuration.tracerFeignLoggerLevel());

        Tracer tracer = configuration.tracer();
        assertEquals(NoopTracerFactory.create().getClass(), tracer.getClass());
    }
}