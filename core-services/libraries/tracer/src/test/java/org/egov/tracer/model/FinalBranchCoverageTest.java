package org.egov.tracer.model;

import org.egov.tracer.config.TestTracerPropertiesChild;
import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FinalBranchCoverageTest {

    @Test
    void lombokCanEqualRejectionBranches() {
        assertFalse(new ApiDetails().equals(new TestApiDetailsChild()));
        assertFalse(new ErrorEntity().equals(new TestErrorEntityChild()));
        assertFalse(new ErrorDetail().equals(new TestErrorDetailChild()));
        assertFalse(new TracerProperties().equals(new TestTracerPropertiesChild()));

        TestErrorEntityChild entityChild = new TestErrorEntityChild();
        entityChild.setErrorCode("x");
        assertFalse(entityChild.equals(new ErrorEntity()));
        assertFalse(new ErrorEntity().equals(entityChild));

        TestErrorDetailChild detailChild = new TestErrorDetailChild();
        detailChild.setApiDetails(ApiDetails.builder().id("1").build());
        assertFalse(detailChild.equals(new ErrorDetail()));
        assertFalse(new ErrorDetail().equals(detailChild));

        TestTracerPropertiesChild propsChild = new TestTracerPropertiesChild();
        propsChild.setRequestLoggingEnabled(true);
        assertFalse(propsChild.equals(new TracerProperties()));
        propsChild.setRequestLoggingEnabled(false);
        propsChild.setKafkaMessageLoggingEnabled(true);
        assertFalse(propsChild.equals(new TracerProperties()));
        propsChild.setKafkaMessageLoggingEnabled(false);
        propsChild.setRestTemplateDetailedLoggingEnabled(true);
        assertFalse(propsChild.equals(new TracerProperties()));
        propsChild.setRestTemplateDetailedLoggingEnabled(false);
        propsChild.setErrorsPublish(true);
        assertFalse(propsChild.equals(new TracerProperties()));
        propsChild.setErrorsPublish(false);
        propsChild.setShouldPublishErrorDetailsFlag(true);
        assertFalse(propsChild.equals(new TracerProperties()));

        TracerProperties enabled = new TracerProperties();
        enabled.setRequestLoggingEnabled(true);
        enabled.setKafkaMessageLoggingEnabled(true);
        propsChild.setRequestLoggingEnabled(true);
        propsChild.setKafkaMessageLoggingEnabled(false);
        assertNotEquals(enabled, propsChild);

        TestTracerPropertiesChild topicChild = new TestTracerPropertiesChild();
        topicChild.setErrorDetailsTopic("detail-topic");
        assertFalse(new TracerProperties().equals(topicChild));
        topicChild.setFilterSkipPattern("/skip");
        TracerProperties withSkip = new TracerProperties();
        withSkip.setErrorDetailsTopic("detail-topic");
        assertNotEquals(withSkip, topicChild);
    }

    @Test
    void apiDetailsHeadersNullVsEmpty() {
        ApiDetails withEmpty = new ApiDetails();
        withEmpty.setRequestHeaders(Collections.emptyMap());
        assertNotEquals(new ApiDetails(), withEmpty);
    }

    @Test
    void errorEntityAndDetailNullCollectionBranches() {
        ErrorEntity withType = new ErrorEntity();
        withType.setErrorType(ErrorType.RECOVERABLE);
        assertNotEquals(new ErrorEntity(), withType);

        ErrorDetail withErrors = new ErrorDetail();
        withErrors.setErrors(List.of());
        assertNotEquals(new ErrorDetail(), withErrors);

        ErrorDetail left = new ErrorDetail();
        left.setErrors(null);
        ErrorDetail right = new ErrorDetail();
        right.setErrors(Collections.emptyList());
        assertNotEquals(left, right);
    }

    @Test
    void tracerPropertiesStringNullVsValueOnEachField() {
        assertNotEquals(new TracerProperties(), withTopic("a"));
        assertNotEquals(new TracerProperties(), withDetailsTopic("a"));
        assertNotEquals(new TracerProperties(), withSkip("/health"));

        TracerProperties a = new TracerProperties();
        a.setErrorsTopic("left");
        TracerProperties b = new TracerProperties();
        b.setErrorsTopic("right");
        assertNotEquals(a, b);
    }

    private static TracerProperties withTopic(String v) {
        TracerProperties p = new TracerProperties();
        p.setErrorsTopic(v);
        return p;
    }

    private static TracerProperties withDetailsTopic(String v) {
        TracerProperties p = new TracerProperties();
        p.setErrorDetailsTopic(v);
        return p;
    }

    private static TracerProperties withSkip(String v) {
        TracerProperties p = new TracerProperties();
        p.setFilterSkipPattern(v);
        return p;
    }

    @Test
    void equalsIdentityBranches() {
        ErrorEntity entityRef = new ErrorEntity();
        assertTrue(entityRef.equals(entityRef));
        ErrorDetail detailRef = new ErrorDetail();
        assertTrue(detailRef.equals(detailRef));
    }

    @Test
    void hashCodeExecutesRemainingLombokBranches() {
        assertDoesNotThrow(
                () -> {
                    ErrorEntity entity = new ErrorEntity();
                    entity.hashCode();
                    entity.setErrorType(ErrorType.RECOVERABLE);
                    entity.setException(new RuntimeException());
                    entity.setAdditionalDetails(Map.of("k", 1));
                    entity.hashCode();

                    ErrorDetail detail = new ErrorDetail();
                    detail.hashCode();
                    detail.setApiDetails(ApiDetails.builder().id("a").build());
                    detail.setErrors(List.of(entity));
                    detail.hashCode();

                    TracerProperties props = new TracerProperties();
                    props.hashCode();
                    props.setErrorsTopic("e");
                    props.setErrorDetailsTopic("d");
                    props.setFilterSkipPattern("/x");
                    props.setRequestLoggingEnabled(true);
                    props.setKafkaMessageLoggingEnabled(true);
                    props.setRestTemplateDetailedLoggingEnabled(true);
                    props.setErrorsPublish(true);
                    props.setShouldPublishErrorDetailsFlag(true);
                    props.hashCode();
                });
    }
}