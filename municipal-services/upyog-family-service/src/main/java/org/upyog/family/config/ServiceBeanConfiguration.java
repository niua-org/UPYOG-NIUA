package org.upyog.family.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestTemplate;

/**
 * Spring Bean definitions for RestTemplate, Jackson ObjectMapper, and Redis for UPYOG services.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Configuration
public class ServiceBeanConfiguration {

    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 5000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 30000;

    @Value("${spring.redis.host}")
    private String redisHost;

    @Value("${spring.redis.port}")
    private int redisPort;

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
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return objectMapper;
    }

    /**
     * Configures the Lettuce Redis connection factory using {@code spring.redis.host} and {@code spring.redis.port}.
     *
     * @return configured RedisConnectionFactory instance
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        return new LettuceConnectionFactory(redisHost, redisPort);
    }

    /**
     * Configures UPYOG's {@link CustomKafkaTemplate} wrapping the auto-configured Spring {@link KafkaTemplate},
     * avoiding importing {@code TracerConfiguration} and its conflicting {@code RestTemplate} bean,
     * overlapping exception advice, and {@code tracer.properties} overrides.
     *
     * @param kafkaTemplate auto-configured Spring KafkaTemplate
     * @return configured CustomKafkaTemplate instance
     */
    @Bean
    public CustomKafkaTemplate<String, Object> customKafkaTemplate(KafkaTemplate<String, Object> kafkaTemplate) {
        return new CustomKafkaTemplate<>(kafkaTemplate);
    }

    /**
     * Configures the RedisTemplate with String keys and JSON-serialized values for distributed
     * OTP session and consent token storage.
     *
     * @param connectionFactory Redis connection factory
     * @return configured RedisTemplate instance
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());

        GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer(objectMapper());
        template.setValueSerializer(serializer);
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }
}
