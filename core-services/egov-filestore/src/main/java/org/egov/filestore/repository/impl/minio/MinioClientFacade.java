package org.egov.filestore.repository.impl.minio;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import io.minio.MinioClient;
import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(value = "isS3Enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
public class MinioClientFacade {

	private final MinioConfig minioConfig;

	public MinioClientFacade(MinioConfig minioConfig) {
		this.minioConfig = minioConfig;
	}

	@Bean
	MinioClient getMinioClient() {
		log.info("Initializing the minio ");
		return MinioClient.builder().endpoint(minioConfig.getEndPoint())
				.credentials(minioConfig.getAccessKey(), minioConfig.getSecretKey()).region(minioConfig.getRegion())
				.build();
	}
}