// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.models.user;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AddressV2Test {

    @Test
    void newInstance_whenCreated_isNotNull() {
        assertThat(new AddressV2()).isNotNull();
    }

    @Test
    void builder_whenDefaultBuilds_isNotNull() {
        assertThat(AddressV2.builder().build()).isNotNull();
    }
}
