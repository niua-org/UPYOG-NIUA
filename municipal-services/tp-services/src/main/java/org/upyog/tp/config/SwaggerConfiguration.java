package org.upyog.tp.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger configuration for the Tree Pruning Services REST APIs.
 */
@Configuration
public class SwaggerConfiguration {

	/**
	 * Builds the OpenAPI specification metadata for the Tree Pruning service.
	 *
	 * @return configured {@link OpenAPI} instance
	 */
	@Bean
	public OpenAPI customOpenAPI() {
		return new OpenAPI()
				.servers(List.of(new Server().url("/tp-services")))
				.info(new Info()
						.title("Tree Pruning Service API")
						.description("API details of  Tree Pruning Service API")
						.version("2.0"));
	}

}
