package org.egov.id.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class PropertiesManagerTest {

	@Test
	void getters_readFromEnvironment() {
		MockEnvironment environment = new MockEnvironment();
		environment.setProperty("invalid.input", "bad");
		environment.setProperty("spring.datasource.url", "jdbc:postgresql://localhost/db");
		environment.setProperty("spring.datasource.username", "user");
		environment.setProperty("spring.datasource.password", "pass");
		environment.setProperty("id.generation.table", "id_generator");
		environment.setProperty("id.sequence.overflow", "overflow");
		environment.setProperty("id.sequence.notfound", "notfound");
		environment.setProperty("id.invalid.format", "invalid");
		environment.setProperty("success", "ok");
		environment.setProperty("failed", "fail");
		environment.setProperty("server.context-path", "/egov-idgen");
		environment.setProperty("city.code.notfound", "city");
		environment.setProperty("id.timezone", "IST");
		PropertiesManager manager = new PropertiesManager(environment);

		assertThat(manager.getInvalidInput()).isEqualTo("bad");
		assertThat(manager.getDbUrl()).isEqualTo("jdbc:postgresql://localhost/db");
		assertThat(manager.getDbUserName()).isEqualTo("user");
		assertThat(manager.getDbPassword()).isEqualTo("pass");
		assertThat(manager.getIdGenerationTable()).isEqualTo("id_generator");
		assertThat(manager.getIdSequenceOverflow()).isEqualTo("overflow");
		assertThat(manager.getIdSequenceNotFound()).isEqualTo("notfound");
		assertThat(manager.getInvalidIdFormat()).isEqualTo("invalid");
		assertThat(manager.getSuccess()).isEqualTo("ok");
		assertThat(manager.getFailed()).isEqualTo("fail");
		assertThat(manager.getServerContextpath()).isEqualTo("/egov-idgen");
		assertThat(manager.getCityCodeNotFound()).isEqualTo("city");
		assertThat(manager.getTimeZone()).isEqualTo("IST");
		assertThat(manager.toString()).contains("PropertiesManager");
	}
}