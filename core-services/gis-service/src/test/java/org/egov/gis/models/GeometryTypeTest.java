package org.egov.gis.models;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class GeometryTypeTest {

    @Test
    void values_coverPointAndPolygon() {
        assertThat(GeometryType.values()).containsExactly(GeometryType.POINT, GeometryType.POLYGON);
        assertThat(GeometryType.POINT.name()).isEqualTo("POINT");
        assertThat(GeometryType.POLYGON.ordinal()).isEqualTo(1);
    }

    @Test
    void constants_storeExpectedValueStrings() throws Exception {
        Field valueField = GeometryType.class.getDeclaredField("value");
        valueField.setAccessible(true);
        assertThat(valueField.get(GeometryType.POINT)).isEqualTo("point");
        assertThat(valueField.get(GeometryType.POLYGON)).isEqualTo("polygon");
    }
}