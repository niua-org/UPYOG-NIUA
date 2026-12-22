// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.models.garbage;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GarbageConnectionLogTest {

    @Test
    void newInstance_whenCreated_isNotNull() {
        assertThat(new GarbageConnectionLog()).isNotNull();
    }

    @Test
    void builder_whenDefaultBuilds_isNotNull() {
        assertThat(GarbageConnectionLog.builder().build()).isNotNull();
    }
}
