package com.example.gateway;
import com.example.gateway.config.ApplicationProperties;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.PropertySource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
@RestController
@EnableScheduling
@PropertySource({"${spring.routes.filepath}"})
public class GatewayApplication {

	private final ApplicationProperties applicationProperties;

	public GatewayApplication(ApplicationProperties applicationProperties) {
		this.applicationProperties = applicationProperties;
	}

	public static void main(String[] args) {
		SpringApplication.run(GatewayApplication.class, args);
	}

	@Value("${egov.user-info-header}")
	private String userInfoHeader;

	@Value("${egov.auth-service-host}")
	private String authServiceHost;

	@Value("${egov.auth-service-uri}")
	private String authServiceUri;

	@Value("${egov.authorize.access.control.host}${egov.authorize.access.control.uri}")
	private String authorizationUrl;

	@Bean
	public RestTemplate restTemplate() {
		return new RestTemplate();
	}

	@Bean
	public MultiStateInstanceUtil centralInstanceUtil() {
		return new MultiStateInstanceUtil();
	}

	/**
	 * This to create a default RedisRateLimiter
	 * @return
	 */
	@Bean
	public RedisRateLimiter redisRateLimiter() {
		return new RedisRateLimiter(applicationProperties.getDefaultReplenishRate(), applicationProperties.getDefaultBurstCapacity());
	}

}