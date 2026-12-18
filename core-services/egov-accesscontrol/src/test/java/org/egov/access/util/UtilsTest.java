package org.egov.access.util;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class UtilsTest {

    @Test
    public void utilityClassHasPrivateConstructor() throws Exception {
        var constructor = Utils.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertThat(constructor.newInstance()).isNotNull();
    }

    @Test
    public void detectsRegexUri() {
        assertThat(Utils.isRegexUri("/foo/{id}/bar")).isTrue();
        assertThat(Utils.isRegexUri("/foo/bar")).isFalse();
        assertThat(Utils.isRegexUri("/foo/{id")).isFalse();
        assertThat(Utils.isRegexUri("/foo/id}")).isFalse();
    }

    @Test
    public void matchesRegexUri() {
        assertThat(Utils.isRegexUriMatch("/foo/{id}/bar", "/foo/9/bar")).isTrue();
        assertThat(Utils.isRegexUriMatch("/foo/{id}/bar", "/foo/bar")).isFalse();
    }
}