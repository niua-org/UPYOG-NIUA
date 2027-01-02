package org.egov.infra.mdms.errors;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodesTest {

  @Test
  void errorCodes_exposeMessages() {
    assertThat(ErrorCodes.DUPLICATE_SCHEMA_CODE).isEqualTo("DUPLICATE_SCHEMA_CODE");
    assertThat(ErrorCodes.INVALID_JSON_MSG).contains("json");
  }

  @Test
  void privateConstructor_canBeInvokedReflectively() throws Exception {
    Constructor<ErrorCodes> constructor = ErrorCodes.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    Object instance = null;
    try {
      instance = constructor.newInstance();
    } catch (InvocationTargetException ignored) {
      // coverage for private ctor
    }
    assertThat(instance).isNull();
  }
}