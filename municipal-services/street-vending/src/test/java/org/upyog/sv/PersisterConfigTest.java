package org.upyog.sv;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Validates that every query in {@code script-backup/sv-services-persister.yml}
 * has an equal number of {@code ?} placeholders and {@code jsonMaps} entries.
 */
class PersisterConfigTest {

	/** Verifies placeholder count equals jsonPath count for all queries in sv-services-persister.yml. */
	@Test
	@SuppressWarnings("unchecked")
	void svServicesPersister_placeholdersMatchJsonMaps() throws Exception {
		Yaml yaml = new Yaml();
		try (InputStream is = getClass().getClassLoader()
				.getResourceAsStream("script-backup/sv-services-persister.yml")) {
			Map<String, Object> root = yaml.load(is);
			Map<String, Object> serviceMaps = (Map<String, Object>) root.get("serviceMaps");
			List<Map<String, Object>> mappings = (List<Map<String, Object>>) serviceMaps.get("mappings");
			for (Map<String, Object> mapping : mappings) {
				String topic = String.valueOf(mapping.get("topic"));
				List<Map<String, Object>> queryMaps = (List<Map<String, Object>>) mapping.get("queryMaps");
				if (queryMaps == null) {
					continue;
				}
				for (Map<String, Object> qm : queryMaps) {
					String query = String.valueOf(qm.get("query"));
					int placeholders = (int) query.chars().filter(ch -> ch == '?').count();
					List<Object> jsonMaps = (List<Object>) qm.get("jsonMaps");
					int jsonCount = jsonMaps == null ? 0 : jsonMaps.size();
					assertEquals(placeholders, jsonCount,
							"Placeholder/jsonMaps mismatch in topic " + topic + " for query: " + query);
				}
			}
		}
	}
}
