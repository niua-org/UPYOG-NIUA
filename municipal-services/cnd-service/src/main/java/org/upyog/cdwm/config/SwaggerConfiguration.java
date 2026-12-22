package org.upyog.cdwm.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger configuration for {@code cnd-service}.
 *
 * Exposes API metadata and server context path ({@code /cnd-service}) for interactive documentation.
 */
@Configuration
public class SwaggerConfiguration {

    /**
     * Builds the OpenAPI specification bean for {@code cnd-service}.
     *
     * @return configured {@link OpenAPI} descriptor
     */
    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .servers(List.of(new Server().url("/cnd-service")))
                .info(new Info()
                        .title("cnd-service API")
                        .description("API details of the cnd-service")
                        .version("2.0"));
    }
}
