package org.egov.infra.mdms.repository.querybuilder;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigQueryBuilderTest {

    @Test
    void sqlConstants_areNonBlank() {
        assertThat(ConfigQueryBuilder.UPDATE_STATUS_QUERY).contains("UPDATE ug_configs");
        assertThat(ConfigQueryBuilder.FIND_BY_ID_QUERY).contains("SELECT");
        assertThat(ConfigQueryBuilder.SEARCH_BASE_QUERY).contains("tenantid");
    }

    @Test
    void privateConstructor_isInaccessible() throws Exception {
        Constructor<ConfigQueryBuilder> constructor = ConfigQueryBuilder.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object instance = null;
        try {
            instance = constructor.newInstance();
        } catch (InvocationTargetException exception) {
            // no-op: some JVMs wrap reflective instantiation
        }
        assertThat(instance).isNull();
    }
}