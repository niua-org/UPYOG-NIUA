package org.egov.gis;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * Covers {@link GisServiceApplication#main(String[])} without starting a full Spring context.
 */
class GisServiceApplicationTest {

    /** Verifies main delegates to SpringApplication.run. */
    @Test
    void main_delegatesToSpringApplicationRun() {
        ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
        try (var springApplication = mockStatic(SpringApplication.class)) {
            springApplication.when(() -> SpringApplication.run(eq(GisServiceApplication.class), eq(new String[]{})))
                    .thenReturn(context);

            GisServiceApplication.main(new String[]{});

            springApplication.verify(() -> SpringApplication.run(GisServiceApplication.class, new String[]{}));
        }
    }

    /** Verifies the default constructor instantiates the application class. */
    @Test
    void defaultConstructor_instantiatesApplicationClass() {
        assertThat(new GisServiceApplication()).isNotNull();
    }
}