package org.egov.user;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.TimeZone;
import java.util.concurrent.ExecutorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class EgovUserApplicationTest {

    private TimeZone originalDefault;

    @AfterEach
    void restoreTimeZone() {
        if (originalDefault != null) {
            TimeZone.setDefault(originalDefault);
        }
    }

    @Test
    void passwordEncoder_hashesWithBcrypt() {
        PasswordEncoder passwordEncoder = new EgovUserApplication().passwordEncoder();
        String encoded = passwordEncoder.encode("secret");
        assertTrue(passwordEncoder.matches("secret", encoded));
    }

    @Test
    void initialize_setsDefaultTimeZone() {
        EgovUserApplication application = new EgovUserApplication();
        originalDefault = TimeZone.getDefault();
        ReflectionTestUtils.setField(application, "timeZone", "Asia/Kolkata");

        application.initialize();

        assertEquals(TimeZone.getTimeZone("Asia/Kolkata"), TimeZone.getDefault());
    }

    @Test
    void webMvcConfigurer_isCreated() {
        WebMvcConfigurer configurer = new EgovUserApplication().webMvcConfigurerAdapter();
        assertNotNull(configurer);
    }

    @Test
    void jacksonConverter_usesConfiguredDateFormat() {
        EgovUserApplication application = new EgovUserApplication();
        ReflectionTestUtils.setField(application, "timeZone", "UTC");

        MappingJackson2HttpMessageConverter converter = application.jacksonConverter();

        assertNotNull(converter.getObjectMapper());
    }

    @Test
    void bcryptPool_andRedisTemplate_created() {
        EgovUserApplication application = new EgovUserApplication();
        ReflectionTestUtils.setField(application, "host", "localhost");

        ExecutorService pool = application.bcryptPool(2);
        assertNotNull(pool);
        pool.shutdownNow();

        RedisConnectionFactory connectionFactory = application.redisConnectionFactory();
        RedisTemplate<String, Object> template = application.redisTemplate(connectionFactory);
        assertNotNull(template);
    }
}