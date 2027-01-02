package org.egov.filestore;

import jakarta.annotation.PostConstruct;
import org.egov.tracer.config.TracerConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.Locale;
import java.util.TimeZone;


@SpringBootApplication
@Import({ TracerConfiguration.class })
public class FileStoreApplication {
	private static final String DATE_FORMAT = "dd-MM-yyyy HH:mm:ss";

	@Value("${app.timezone}")
	private String timeZone;

	@PostConstruct
	public void initialize() {
		TimeZone.setDefault(TimeZone.getTimeZone(timeZone));
	}

	@Bean
	public MappingJackson2HttpMessageConverter jacksonConverter() {
		ObjectMapper mapper = Jackson2ObjectMapperBuilder.json()
				.findModulesViaServiceLoader(false)
				.modules(Collections.emptyList())
				.failOnUnknownProperties(true)
				.defaultViewInclusion(true)
				.featuresToEnable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
				.simpleDateFormat(DATE_FORMAT)
				.locale(Locale.ENGLISH)
				.timeZone(TimeZone.getTimeZone(timeZone))
				.build();
		return new MappingJackson2HttpMessageConverter(mapper);
	}

	@Bean
	public ObjectMapper getObjectMapper() {

		ObjectMapper objectMapper = new ObjectMapper();
		objectMapper.setTimeZone(TimeZone.getTimeZone(timeZone));
		objectMapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
		return objectMapper;
	}

	public static void main(String[] args) {

		SpringApplication.run(FileStoreApplication.class, args);
	}
}
