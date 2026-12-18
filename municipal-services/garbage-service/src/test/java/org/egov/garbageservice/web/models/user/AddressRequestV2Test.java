// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.models.user;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AddressRequestV2Test {

    @Test
    void newInstance_whenCreated_isNotNull() {
        assertThat(new AddressRequestV2()).isNotNull();
    }

    @Test
    void builder_whenDefaultBuilds_isNotNull() {
        assertThat(AddressRequestV2.builder().build()).isNotNull();
    }
}
