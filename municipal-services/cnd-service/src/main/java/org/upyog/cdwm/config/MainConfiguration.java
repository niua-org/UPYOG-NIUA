package org.upyog.cdwm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

import java.util.TimeZone;
import jakarta.annotation.PostConstruct;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.config.TracerConfiguration;


/**
 * Core Spring configuration for timezone and Jackson JSON serialization in {@code cnd-service}.
 *
 * Configures the JVM default timezone from {@code app.timezone} and provides a shared
 * {@link ObjectMapper} that ignores unknown properties during deserialization.
 */
@Import({TracerConfiguration.class})
public class MainConfiguration {

    @Value("${app.timezone}")
    private String timeZone;

    /**
     * Sets the default JVM timezone after bean construction using {@code app.timezone}.
     */
    @PostConstruct
    public void initialize() {
        TimeZone.setDefault(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Creates a Jackson {@link ObjectMapper} configured with the application timezone
     * and tolerant of unknown JSON properties.
     *
     * @return configured {@link ObjectMapper} instance
     */
    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).setTimeZone(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Registers the HTTP message converter backed by the configured {@link ObjectMapper}.
     *
     * @param objectMapper the shared Jackson mapper bean
     * @return configured {@link MappingJackson2HttpMessageConverter}
     */
    @Bean
    @Autowired
    public MappingJackson2HttpMessageConverter jacksonConverter(ObjectMapper objectMapper) {
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter();
        converter.setObjectMapper(objectMapper);
        return converter;
    }
}