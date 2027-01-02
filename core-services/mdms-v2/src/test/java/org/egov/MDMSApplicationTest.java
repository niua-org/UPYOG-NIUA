package org.egov;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.boot.SpringApplication;

class MDMSApplicationTest {

  @Test
  void main_startsSpringApplication() {
    try (MockedStatic<SpringApplication> spring = Mockito.mockStatic(SpringApplication.class)) {
      MDMSApplication.main(new String[] {"--spring.main.web-application-type=none"});
      spring.verify(() -> SpringApplication.run(MDMSApplication.class, new String[] {
          "--spring.main.web-application-type=none"
      }));
    }
  }
}