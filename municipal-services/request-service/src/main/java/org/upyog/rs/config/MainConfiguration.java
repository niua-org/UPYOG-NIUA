package org.upyog.rs.config;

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
 * Core Spring configuration for timezone initialization and Jackson JSON serialization.
 */
@Import({TracerConfiguration.class})
public class MainConfiguration {

    @Value("${app.timezone}")
    private String timeZone;

    /**
     * Sets the JVM default timezone from {@code app.timezone} after bean construction.
     */
    @PostConstruct
    public void initialize() {
        TimeZone.setDefault(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Creates a configured {@link ObjectMapper} that ignores unknown JSON properties
     * and uses the configured application timezone.
     *
     * @return configured {@link ObjectMapper} bean
     */
    @Bean
    public ObjectMapper objectMapper(){
    return new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).setTimeZone(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Creates the HTTP message converter backed by the application {@link ObjectMapper}.
     *
     * @param objectMapper configured Jackson mapper
     * @return {@link MappingJackson2HttpMessageConverter} bean
     */
    @Bean
    @Autowired
    public MappingJackson2HttpMessageConverter jacksonConverter(ObjectMapper objectMapper) {
    MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter();
    converter.setObjectMapper(objectMapper);
    return converter;
    }
}