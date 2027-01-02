package org.egov.infra.mdms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ensures the Spring context starts with constructor-injected beans and without
 * invalid {@code @Component} types that only declare private constructors.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
class MDMSApplicationContextTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void applicationContextStarts() {
        assertThat(applicationContext).isNotNull();
    }
}