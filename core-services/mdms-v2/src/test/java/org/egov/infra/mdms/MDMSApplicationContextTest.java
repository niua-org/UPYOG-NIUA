package org.egov.infra.mdms;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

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

    @Test
    void applicationContextStarts() {
        // Context load is the assertion; failures surface missing constructors or bad beans.
    }
}