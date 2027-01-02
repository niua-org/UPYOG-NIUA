package org.egov.filestore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

class FileStoreApplicationTest {

	private TimeZone originalDefaultTimeZone;

	@BeforeEach
	void saveDefaultTimeZone() {
		originalDefaultTimeZone = TimeZone.getDefault();
	}

	@AfterEach
	void restoreDefaultTimeZone() {
		TimeZone.setDefault(originalDefaultTimeZone);
	}

	@Test
	void beans_configureJacksonWithTimezone() {
		FileStoreApplication app = new FileStoreApplication();
		ReflectionTestUtils.setField(app, "timeZone", "Asia/Kolkata");
		app.initialize();

		MappingJackson2HttpMessageConverter converter = app.jacksonConverter();
		ObjectMapper httpMapper = converter.getObjectMapper();
		assertNotNull(httpMapper);
		assertTrue(httpMapper.getDeserializationConfig()
				.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES));
		assertTrue(httpMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
		assertTrue(httpMapper.isEnabled(MapperFeature.DEFAULT_VIEW_INCLUSION));
		assertEquals(0, httpMapper.getRegisteredModuleIds().size());

		ObjectMapper mapper = app.getObjectMapper();
		assertNotNull(mapper);
		assertFalse(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
	}
}