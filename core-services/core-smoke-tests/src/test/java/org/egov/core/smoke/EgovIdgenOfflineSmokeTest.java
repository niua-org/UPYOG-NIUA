package org.egov.core.smoke;

import org.junit.jupiter.api.Tag;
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

@Tag("offline")
class EgovIdgenOfflineSmokeTest {

	private static final Set<String> CONTRACT_PATHS = Set.of("/id/_generate");

	@Test
	void servicesYaml_registersEgovIdgenBasePath() {
		Map<String, Object> root = loadYamlResource("/services.yaml");
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> services = (List<Map<String, Object>>) root.get("services");
		Map<String, Object> idgen = services.stream()
				.filter(s -> "egov-idgen".equals(s.get("name")))
				.findFirst()
				.orElseThrow();
		assertThat(idgen.get("basePath")).isEqualTo("/egov-idgen");
	}

	@Test
	void openapiContract_matchesIdGenerationController() throws IOException {
		Path contract = Path.of("").toAbsolutePath()
				.resolve("../egov-idgen/src/main/resources/egov-idgen-contract.yml")
				.normalize();
		assertThat(Files.exists(contract)).as("contract at %s", contract).isTrue();
		Object loaded = new Yaml().load(Files.readString(contract));
		assertThat(loaded).isInstanceOf(Map.class);
		@SuppressWarnings("unchecked")
		Map<String, Object> paths = (Map<String, Object>) ((Map<String, Object>) loaded).get("paths");
		assertThat(paths.keySet()).containsAll(CONTRACT_PATHS);
		@SuppressWarnings("unchecked")
		Map<String, Object> generatePost = (Map<String, Object>) ((Map<String, Object>) paths.get("/id/_generate"))
				.get("post");
		Map<?, ?> responses = (Map<?, ?>) generatePost.get("responses");
		assertThat(responses.containsKey("200")).isTrue();
		assertThat(responses.containsKey("400")).isTrue();
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> loadYamlResource(String name) {
		InputStream in = EgovIdgenOfflineSmokeTest.class.getResourceAsStream(name);
		assertThat(in).isNotNull();
		return (Map<String, Object>) new Yaml().load(in);
	}
}