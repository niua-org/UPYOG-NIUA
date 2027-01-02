package org.egov.wf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

class MainTest {

    @Test
    void objectMapperHonoursTimezoneAndFeatures() {
        Main application = new Main();
        ReflectionTestUtils.setField(application, "timeZone", "UTC");

        ObjectMapper mapper = application.objectMapper();

        assertThat(mapper.getDeserializationConfig().isEnabled(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY))
                .isTrue();
        assertThat(mapper.getDeserializationConfig().isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES))
                .isFalse();
        assertThat(mapper.getSerializationConfig().getTimeZone()).isEqualTo(TimeZone.getTimeZone("UTC"));
    }
}
