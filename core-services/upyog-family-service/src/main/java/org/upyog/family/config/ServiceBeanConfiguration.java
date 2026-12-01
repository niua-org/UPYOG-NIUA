package org.upyog.family.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Spring Bean definitions for RestTemplate and Jackson ObjectMapper for UPYOG services.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Configuration
public class ServiceBeanConfiguration {

    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 5000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 30000;

    /**
     * Configures the primary RestTemplate bean with bounded connect and read timeouts
     * for UPYOG inter-service HTTP communications.
     *
     * @return configured RestTemplate instance
     */
    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(DEFAULT_CONNECT_TIMEOUT_MS);
        requestFactory.setReadTimeout(DEFAULT_READ_TIMEOUT_MS);
        return new RestTemplate(requestFactory);
    }

    /**
     * Configures the primary ObjectMapper bean for JSON serialization and deserialization in UPYOG.
     * Disables FAIL_ON_UNKNOWN_PROPERTIES to maintain forward and backward contract compatibility.
     *
     * @return configured ObjectMapper instance
     */
    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return objectMapper;
    }
}
