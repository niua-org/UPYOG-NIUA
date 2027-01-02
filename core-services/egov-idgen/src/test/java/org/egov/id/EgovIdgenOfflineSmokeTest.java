package org.egov.id;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline smoke checks for OpenAPI contract and shared smoke-test service registration (no cluster).
 */
class EgovIdgenOfflineSmokeTest {

	private static final Set<String> CONTRACT_PATHS = Set.of("/id/_generate");

	@Test
	void coreSmokeServicesYaml_registersEgovIdgenBasePath() throws IOException {
		Path servicesYaml = Path.of("..", "core-smoke-tests", "src", "test", "resources", "services.yaml")
				.toAbsolutePath()
				.normalize();
		assertThat(Files.exists(servicesYaml)).as("services.yaml at %s", servicesYaml).isTrue();
		Object loaded = new Yaml().load(Files.readString(servicesYaml));
		assertThat(loaded).isInstanceOf(Map.class);
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> services = (List<Map<String, Object>>) ((Map<String, Object>) loaded).get("services");
		Map<String, Object> idgen = services.stream()
				.filter(s -> "egov-idgen".equals(s.get("name")))
				.findFirst()
				.orElseThrow();
		assertThat(idgen).containsEntry("basePath", "/egov-idgen");
	}

	@Test
	void openapiContract_matchesIdGenerationController() throws IOException {
		Path contract = Path.of("src", "main", "resources", "egov-idgen-contract.yml").toAbsolutePath().normalize();
		assertThat(Files.exists(contract)).as("contract at %s", contract).isTrue();
		Object loaded = new Yaml().load(Files.readString(contract));
		assertThat(loaded).isInstanceOf(Map.class);
		@SuppressWarnings("unchecked")
		Map<String, Object> paths = (Map<String, Object>) ((Map<String, Object>) loaded).get("paths");
		assertThat(paths.keySet()).containsAll(CONTRACT_PATHS);
		@SuppressWarnings("unchecked")
		Map<String, Object> generatePost = (Map<String, Object>) ((Map<String, Object>) paths.get("/id/_generate"))
				.get("post");
		@SuppressWarnings("unchecked")
		Map<String, Object> responses = (Map<String, Object>) generatePost.get("responses");
		assertThat(responses).containsKey("200");
		assertThat(responses).containsKey("400");
	}

	@Test
	void openapiContract_isOnClasspathForPackagedDeployments() {
		InputStream in = getClass().getClassLoader().getResourceAsStream("egov-idgen-contract.yml");
		assertThat(in).isNotNull();
		@SuppressWarnings("unchecked")
		Map<String, Object> root = (Map<String, Object>) new Yaml().load(in);
		@SuppressWarnings("unchecked")
		Map<String, Object> paths = (Map<String, Object>) root.get("paths");
		assertThat(paths).containsKey("/id/_generate");
	}
}