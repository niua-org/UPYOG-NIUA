package org.egov.filestore.repository.impl.minio;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.minio.MinioClient;

class MinioClientFacadeTest {

	@Test
	void getMinioClient_buildsClientFromConfig() {
		MinioConfig minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "endPoint", "http://localhost:9000");
		ReflectionTestUtils.setField(minioConfig, "accessKey", "minioadmin");
		ReflectionTestUtils.setField(minioConfig, "secretKey", "minioadmin");
		ReflectionTestUtils.setField(minioConfig, "region", "us-east-1");

		MinioClientFacade facade = new MinioClientFacade(minioConfig);
		MinioClient client = facade.getMinioClient();
		assertNotNull(client);
	}
}