package org.egov.gis.models;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

/** Ensures {@link GeometryType} enum constants and stored values are stable. */
class GeometryTypeTest {

    /** Verifies enum values include POINT and POLYGON with expected ordinals. */
    @Test
    void values_coverPointAndPolygon() {
        assertThat(GeometryType.values()).containsExactly(GeometryType.POINT, GeometryType.POLYGON);
        assertThat(GeometryType.POINT.name()).isEqualTo("POINT");
        assertThat(GeometryType.POLYGON.ordinal()).isEqualTo(1);
    }

    /** Verifies each constant stores the expected lowercase value string. */
    @Test
    void constants_storeExpectedValueStrings() throws Exception {
        Field valueField = GeometryType.class.getDeclaredField("value");
        valueField.setAccessible(true);
        assertThat(valueField.get(GeometryType.POINT)).isEqualTo("point");
        assertThat(valueField.get(GeometryType.POLYGON)).isEqualTo("polygon");
    }
}
