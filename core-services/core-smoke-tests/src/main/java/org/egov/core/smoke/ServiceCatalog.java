package org.egov.core.smoke;

import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads service entries from the packaged {@code services.yaml} catalog. */
public final class ServiceCatalog {

    private ServiceCatalog() {
    }

    public static List<ServiceDefinition> load(InputStream in) {
        if (in == null) {
            throw new IllegalStateException("services.yaml is not on the classpath");
        }
        Object loaded = new Yaml().load(in);
        if (!(loaded instanceof Map<?, ?> root)) {
            throw new IllegalStateException("services.yaml must be a map");
        }
        Object raw = root.get("services");
        if (!(raw instanceof List<?> list)) {
            throw new IllegalStateException("services.yaml has no services list");
        }
        List<ServiceDefinition> defs = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                defs.add(ServiceDefinition.from(map));
            }
        }
        return defs;
    }

    public static List<ServiceDefinition> loadFromClasspath() {
        InputStream in = ServiceCatalog.class.getResourceAsStream("/services.yaml");
        return load(in);
    }
}