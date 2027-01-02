package org.egov.infra.mdms.utils;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorUtilTest {

    @Test
    void throwCustomExceptions_emptyMap_doesNothing() {
        assertThatCode(() -> ErrorUtil.throwCustomExceptions(Collections.emptyMap()))
                .doesNotThrowAnyException();
    }

    @Test
    void throwCustomExceptions_nonEmptyMap_throws() {
        Map<String, String> errors = Map.of("CODE", "message");
        assertThatThrownBy(() -> ErrorUtil.throwCustomExceptions(errors))
                .isInstanceOf(CustomException.class);
    }
}