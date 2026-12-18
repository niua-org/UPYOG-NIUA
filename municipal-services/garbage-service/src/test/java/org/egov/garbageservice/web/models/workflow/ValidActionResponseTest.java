// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.models.workflow;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ValidActionResponseTest {

    @Test
    void newInstance_whenCreated_isNotNull() {
        assertThat(new ValidActionResponse()).isNotNull();
    }

    @Test
    void builder_whenDefaultBuilds_isNotNull() {
        assertThat(ValidActionResponse.builder().build()).isNotNull();
    }

}
