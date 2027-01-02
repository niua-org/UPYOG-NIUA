package org.egov.core.smoke;

/** Joins gateway base paths with relative health, read, and auth paths. */
public final class SmokeUrlBuilder {

    private SmokeUrlBuilder() {
    }

    public static String endpoint(String basePath, String path) {
        String suffix = path.startsWith("/") ? path : "/" + path;
        if (basePath == null || basePath.isBlank()) {
            return suffix;
        }
        String prefix = basePath.startsWith("/") ? basePath : "/" + basePath;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        if (suffix.equals(prefix) || suffix.startsWith(prefix + "/")) {
            return suffix;
        }
        return prefix + suffix;
    }
}