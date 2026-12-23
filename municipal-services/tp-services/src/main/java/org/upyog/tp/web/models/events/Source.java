package org.upyog.tp.web.models.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Origin channel enum (webapp or mobileapp) for a user notification {@link Event}.
 */
public enum Source {
	WEBAPP("WEBAPP"), MOBILEAPP("MOBILEAPP");

	private String value;

	Source(String value) {
		this.value = value;
	}

	@Override
	@JsonValue
	public String toString() {
		return name();
	}

	@JsonCreator
	public static Source fromValue(String passedValue) {
		for (Source obj : Source.values()) {
			if (String.valueOf(obj.value).equals(passedValue.toUpperCase())) {
				return obj;
			}
		}
		return null;
	}

}
