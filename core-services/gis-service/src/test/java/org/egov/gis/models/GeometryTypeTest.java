package org.egov.gis.models;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeometryTypeTest {

    @Test
    void values_coverPointAndPolygon() {
        assertThat(GeometryType.values()).containsExactly(GeometryType.POINT, GeometryType.POLYGON);
    }
}