package org.egov.filestore;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

class FileStoreApplicationTest {

	@Test
	void beans_configureJacksonWithTimezone() {
		FileStoreApplication app = new FileStoreApplication();
		ReflectionTestUtils.setField(app, "timeZone", "Asia/Kolkata");
		app.initialize();

		MappingJackson2HttpMessageConverter converter = app.jacksonConverter();
		assertNotNull(converter.getObjectMapper());

		ObjectMapper mapper = app.getObjectMapper();
		assertNotNull(mapper);
		assertFalse(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
	}
}