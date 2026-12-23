package org.upyog.family;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.upyog.family.support.IntegrationInfrastructure;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.upyog.family.domain.validator.AddMemberValidator;
import org.upyog.family.domain.validator.FamilyValidator;
import org.upyog.family.domain.validator.JoinFamilyValidator;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Loads the full Spring application context (not sliced {@code @WebMvcTest}) to catch
 * constructor-injection / bean wiring regressions that unit tests can miss.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("startup-test")
class FamilyApplicationContextStartupTest {

    @Autowired
    private ApplicationContext applicationContext;

    @BeforeAll
    static void requireLocalPostgresAndRedis() {
        assumeTrue(IntegrationInfrastructure.isStartupInfrastructureAvailable(),
                "Skipping full context startup test: local Postgres (5432) and Redis (6379) required");
    }

    @Test
    @DisplayName("Spring context starts and wires core validators and application bean")
    void applicationContextWiresCoreBeans() {
        assertNotNull(applicationContext.getBean(FamilyApplication.class));
        assertNotNull(applicationContext.getBean(FamilyValidator.class));
        assertNotNull(applicationContext.getBean(AddMemberValidator.class));
        assertNotNull(applicationContext.getBean(JoinFamilyValidator.class));
    }
}