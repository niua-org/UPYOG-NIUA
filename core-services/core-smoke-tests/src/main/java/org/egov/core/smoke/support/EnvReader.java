package org.egov.core.smoke.support;

import java.util.Optional;
import java.util.function.UnaryOperator;

/** Resolves configuration from environment variables and system properties. */
public final class EnvReader {

    private final UnaryOperator<String> environment;
    private final UnaryOperator<String> properties;

    public EnvReader(UnaryOperator<String> environment, UnaryOperator<String> properties) {
        this.environment = environment;
        this.properties = properties;
    }

    public static EnvReader system() {
        return new EnvReader(System::getenv, System::getProperty);
    }

    public String read(String name) {
        String fromEnv = environment.apply(name);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return properties.apply(name);
    }

    public Optional<String> optional(String name) {
        String value = read(name);
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(value.trim());
    }

    public Optional<String> optionalProperty(String name) {
        String value = properties.apply(name);
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(value.trim());
    }
}