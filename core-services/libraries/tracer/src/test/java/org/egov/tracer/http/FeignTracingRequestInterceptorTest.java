package org.egov.tracer.http;

import feign.Request;
import feign.RequestTemplate;
import feign.Target;
import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;
import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_HEADER;
import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.egov.tracer.constants.TracerConstants.TENANTID_MDC;
import static org.junit.jupiter.api.Assertions.*;

class FeignTracingRequestInterceptorTest {

    private TracerProperties properties;
    private FeignTracingRequestInterceptor interceptor;

    @BeforeEach
    void setUp() {
        properties = new TracerProperties();
        interceptor = new FeignTracingRequestInterceptor(properties);
        MDC.put(CORRELATION_ID_MDC, "cid");
        MDC.put(TENANTID_MDC, "t1");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void applySkipsNullMdcValues() {
        MDC.clear();
        RequestTemplate template = new RequestTemplate();
        template.method(Request.HttpMethod.GET);
        interceptor.apply(template);
        assertFalse(template.headers().containsKey(CORRELATION_ID_HEADER));
    }

    @Test
    void applySetsHeadersAndLogsWithoutDetailedBody() {
        RequestTemplate template = new RequestTemplate();
        template.method(Request.HttpMethod.GET);
        template.uri("/path");
        interceptor.apply(template);

        assertEquals("cid", template.headers().get(CORRELATION_ID_HEADER).iterator().next());
        assertEquals("t1", template.headers().get("tenantId").iterator().next());
    }

    @Test
    void detailedLoggingIncludesBody() {
        properties.setRestTemplateDetailedLoggingEnabled(true);
        RequestTemplate template = new RequestTemplate();
        template.method(Request.HttpMethod.POST);
        template.uri("/path");
        template.body("{\"x\":1}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        interceptor.apply(template);
        assertNotNull(template.body());
    }

    @Test
    void skipsHeadersWhenAlreadyPresent() {
        RequestTemplate template = new RequestTemplate();
        template.header(CORRELATION_ID_HEADER, "existing");
        template.header("tenantId", "existing-tenant");
        template.method(Request.HttpMethod.GET);
        interceptor.apply(template);
        assertEquals("existing", template.headers().get(CORRELATION_ID_HEADER).iterator().next());
    }

    @Test
    void resolveUrlUsesFeignTarget() {
        properties.setRestTemplateDetailedLoggingEnabled(true);
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(new Target.HardCodedTarget<>(Object.class, "http://base", "svc"));
        template.uri("/sub");
        template.method(Request.HttpMethod.GET);
        MDC.put(CORRELATION_ID_MDC, "trace-1");
        interceptor.apply(template);
        assertEquals("trace-1", template.headers().get(CORRELATION_ID_HEADER).iterator().next());
    }
}