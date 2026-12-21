package org.egov.filestore;

import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

class FileStoreApplicationMainTest {

	@Test
	void main_startsSpringApplication() {
		try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
			spring.when(() -> SpringApplication.run(FileStoreApplication.class, new String[] {})).thenReturn(null);
			FileStoreApplication.main(new String[] {});
			spring.verify(() -> SpringApplication.run(FileStoreApplication.class, new String[] {}));
		}
	}
}