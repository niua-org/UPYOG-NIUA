package org.egov;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

class PtIdGenerationApplicationTest {

	@Test
	void main_invokesSpringApplicationRun() {
		try (MockedStatic<SpringApplication> spring = Mockito.mockStatic(SpringApplication.class)) {
			ConfigurableApplicationContext context = Mockito.mock(ConfigurableApplicationContext.class);
			spring.when(() -> SpringApplication.run(PtIdGenerationApplication.class, new String[] {}))
					.thenReturn(context);
			PtIdGenerationApplication.main(new String[] {});
			spring.verify(() -> SpringApplication.run(PtIdGenerationApplication.class, new String[] {}));
		}
	}
}