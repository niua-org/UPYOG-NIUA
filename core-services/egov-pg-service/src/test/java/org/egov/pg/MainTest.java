package org.egov.pg;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

@RunWith(MockitoJUnitRunner.class)
public class MainTest {

    @Test
    public void defaultConstructorTest() {
        assertNotNull(new Main());
    }

    @Test
    public void mainStartsSpringApplicationTest() {
        ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.run(eq(Main.class), any(String[].class))).thenReturn(context);
            Main.main(new String[] {"--spring.main.web-application-type=none"});
            spring.verify(() -> SpringApplication.run(eq(Main.class), any(String[].class)));
        }
    }
}