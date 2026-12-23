package org.egov.user.smoke;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline smoke for egov-user OpenAPI contract (no live stack).
 */
@Tag("offline")
class EgovUserContractOfflineSmokeTest {

    private static final Set<String> CONTRACT_PATHS = Set.of(
            "/_create",
            "/_search",
            "/citizen/_create",
            "/users/v2/_login",
            "/oauth/token",
            "/profile/_search",
            "/password/_update");

    @Test
    void bundledContract_exposesCoreUserAndOAuthPaths() throws Exception {
        Path moduleRoot = ContractSmokeSupport.moduleRoot();
        Path contract = ContractSmokeSupport.resolveBundledContract(moduleRoot);
        Map<String, Object> spec = parseContract(contract);
        assertContract(spec);
    }

    @Test
    void docsContract_matchesBundledBasePathAndPathsWhenPresent() throws Exception {
        Path moduleRoot = ContractSmokeSupport.moduleRoot();
        Path docs = ContractSmokeSupport.resolveDocsContract(moduleRoot);
        if (docs == null) {
            return;
        }
        Map<String, Object> bundled = parseContract(ContractSmokeSupport.resolveBundledContract(moduleRoot));
        Map<String, Object> fromDocs = parseContract(docs);
        assertThat(fromDocs.get("basePath")).isEqualTo(bundled.get("basePath"));
        @SuppressWarnings("unchecked")
        Map<String, Object> bundledPaths = (Map<String, Object>) bundled.get("paths");
        @SuppressWarnings("unchecked")
        Map<String, Object> docsPaths = (Map<String, Object>) fromDocs.get("paths");
        assertThat(docsPaths.keySet()).containsAll(bundledPaths.keySet());
    }

    private static void assertContract(Map<String, Object> spec) {
        assertThat(spec.get("basePath")).isEqualTo("/user");
        @SuppressWarnings("unchecked")
        Map<String, Object> paths = (Map<String, Object>) spec.get("paths");
        assertThat(paths.keySet()).containsAll(CONTRACT_PATHS);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseContract(Path contract) throws Exception {
        Object loaded = new Yaml().load(ContractSmokeSupport.readUtf8(contract));
        assertThat(loaded).isInstanceOf(Map.class);
        return (Map<String, Object>) loaded;
    }
}