package org.egov.core.smoke;

import java.util.Map;

/**
 * One row from {@code services.yaml}. Empty path fields mean the check is skipped at runtime.
 */
public record ServiceDefinition(
        String name,
        String basePath,
        String healthPath,
        String versionPath,
        String readPath,
        String writePath,
        String authPath,
        String tenantPath) {

    public static ServiceDefinition from(Map<?, ?> map) {
        return new ServiceDefinition(
                text(map.get("name")),
                text(map.get("basePath")),
                text(map.get("healthPath")),
                text(map.get("versionPath")),
                text(map.get("readPath")),
                text(map.get("writePath")),
                text(map.get("authPath")),
                text(map.get("tenantPath")));
    }

    public boolean has(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {
        return name;
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }
}