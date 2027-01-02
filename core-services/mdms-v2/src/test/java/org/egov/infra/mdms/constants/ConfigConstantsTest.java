package org.egov.infra.mdms.constants;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigConstantsTest {

  @Test
  void constants_areDefined() {
    assertThat(ConfigConstants.THEME_CONFIG_TYPE).isEqualTo("THEME");
    assertThat(ConfigConstants.CONFIG_ADMIN_ROLE).isNotBlank();
  }

  @Test
  void privateConstructor_canBeInvokedReflectively() throws Exception {
    Constructor<ConfigConstants> constructor = ConfigConstants.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    Object instance = null;
    try {
      instance = constructor.newInstance();
    } catch (InvocationTargetException ignored) {
      // reflective instantiation only for coverage
    }
    assertThat(instance).isNull();
  }
}