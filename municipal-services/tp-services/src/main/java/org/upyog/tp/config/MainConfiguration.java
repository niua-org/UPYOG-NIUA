package org.upyog.tp.config;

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
 * Main Spring configuration class providing Jackson {@link com.fasterxml.jackson.databind.ObjectMapper} and timezone setup.
 */
@Import({TracerConfiguration.class})
public class MainConfiguration {

    @Value("${app.timezone}")
    private String timeZone;

    /**
     * Initializes the default JVM timezone from {@code app.timezone}.
     */
    @PostConstruct
    public void initialize() {
        TimeZone.setDefault(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Creates the shared Jackson {@link ObjectMapper} configured with the service timezone.
     *
     * @return configured {@link ObjectMapper}
     */
    @Bean
    public ObjectMapper objectMapper(){
        return new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).setTimeZone(TimeZone.getTimeZone(timeZone));
    }

    /**
     * Creates the Jackson HTTP message converter using the configured {@link ObjectMapper}.
     *
     * @param objectMapper the Jackson object mapper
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