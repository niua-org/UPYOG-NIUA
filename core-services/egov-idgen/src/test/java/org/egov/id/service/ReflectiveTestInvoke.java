package org.egov.id.service;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Sonar-friendly reflective invocation: one throwing call site for assertThrows lambdas.
 */
final class ReflectiveTestInvoke {

	private ReflectiveTestInvoke() {
	}

	static Object invoke(Method method, Object target, Object... args) {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException ex) {
			Throwable cause = ex.getCause();
			if (cause instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(cause);
		} catch (IllegalAccessException ex) {
			throw new IllegalStateException(ex);
		}
	}
}