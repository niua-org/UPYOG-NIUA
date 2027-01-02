package org.egov.filestore;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Loads the full Spring application context (constructor-injected beans, conditional MinIO wiring,
 * JPA) the way {@code java -jar} does. Fails fast if a component is missing an injectable
 * constructor or required dependency wiring.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("context-test")
class FileStoreApplicationContextTest {

	@Test
	void contextLoads() {
	}
}