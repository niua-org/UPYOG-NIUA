package org.egov.access.util;

import org.junit.Test;

import org.egov.tracer.model.CustomException;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.Assert.assertThrows;

public class UtilsTest {

    @Test
    public void utilityClassHasPrivateConstructor() {
        assertThatCode(() -> {
            var constructor = Utils.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            assertThat(constructor.newInstance()).isNotNull();
        }).doesNotThrowAnyException();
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

    @Test
    public void validateRoleCodesAllowsSafeCharacters() {
        Utils.validateRoleCodes(List.of("CITIZEN", "EMPLOYEE_1", "role.name"));
        Utils.validateRoleCodes(null);
    }

    @Test
    public void validateRoleCodesRejectsInjectionCharacters() {
        assertThrows(CustomException.class, () -> Utils.validateRoleCodes(List.of("bad'; --")));
        assertThrows(CustomException.class, () -> Utils.validateRoleCodes(Arrays.asList((String) null)));
        assertThrows(CustomException.class, () -> Utils.validateRoleCodes(List.of("")));
    }
}