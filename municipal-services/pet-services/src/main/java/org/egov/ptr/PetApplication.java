package org.egov.ptr;

import java.util.TimeZone;

import javax.sql.DataSource;

import org.egov.tracer.config.TracerConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;

/** Starts the PET service and configures shared JSON and scheduler-lock beans. */
@SpringBootApplication
@ComponentScan(basePackages = { "org.egov.ptr", "org.egov.ptr.web.controllers", "org.egov.ptr.config",
		"org.egov.ptr.repository", "org.egov.encryption", "org.egov.common" })
@Import({ TracerConfiguration.class })
@EnableScheduling
public class PetApplication {

	@Value("${app.timezone}")
	private String timeZone;

	/** Creates the PET mapper without failing on unknown properties. */
	@Bean("ptrObjectMapper")
	@Primary
	public ObjectMapper objectMapper() {
		return new ObjectMapper()
//				.configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES, true)
				.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).setTimeZone(TimeZone.getTimeZone(timeZone));
	}

	/**
	 * Configures the ShedLock LockProvider bean using JDBC.
	 * <p>
	 * This bean sets up ShedLock to use the application's shared database for acquiring and managing distributed locks.
	 * It uses Spring's JdbcTemplate and ensures all instances of the service check and update the same `shedlock` table,
	 * enabling only one instance to run a scheduled task at any given time.
	 * <p>
	 * The `.usingDbTime()` ensures that all instances rely on the database server's time to avoid clock drift issues
	 * across different machines.
	 *
	 * @param dataSource the shared application DataSource
	 * @return a configured LockProvider instance for ShedLock
	 */
	@Bean
	public LockProvider lockProvider(DataSource dataSource) {
		return new JdbcTemplateLockProvider(
			JdbcTemplateLockProvider.Configuration.builder()
				.withJdbcTemplate(new JdbcTemplate(dataSource))
				.usingDbTime()
				.build()
		);
	}

	/**
	 * Starts the Spring Boot application.
	 *
	 * @param args command-line arguments
	 * @throws Exception if application startup fails
	 */
	public static void main(String[] args) throws Exception {
		SpringApplication.run(PetApplication.class, args);
	}

}
