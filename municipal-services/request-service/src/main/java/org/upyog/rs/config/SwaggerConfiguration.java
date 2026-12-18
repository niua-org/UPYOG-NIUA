package org.upyog.rs.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger configuration for the Request Service API documentation.
 */
@Configuration
public class SwaggerConfiguration {

	/**
	 * Builds the OpenAPI specification metadata and server base path for Request Service.
	 *
	 * @return configured {@link OpenAPI} instance
	 */
	@Bean
	public OpenAPI customOpenAPI() {
		return new OpenAPI()
				.servers(List.of(new Server().url("/request-service")))
				.info(new Info()
						.title("Request Service API")
						.description("API details of  Request Service API")
						.version("2.0"));
	}
}
