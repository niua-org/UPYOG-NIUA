// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.models.billing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DemandDetailTest {

    @Test
    void newInstance_whenCreated_isNotNull() {
        assertThat(new DemandDetail()).isNotNull();
    }

    @Test
    void builder_whenDefaultBuilds_isNotNull() {
        assertThat(DemandDetail.builder().build()).isNotNull();
    }
}
