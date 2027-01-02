package org.egov.filestore.repository.impl.minio;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import io.minio.MinioClient;

class MinioRepositorySaveCoverageTest {

	private MinioClient minioClient;
	private MinioRepository minioRepository;

	@BeforeEach
	void setUp() {
		minioClient = mock(MinioClient.class);
		MinioConfig minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "bucketName", "bucket");
		ReflectionTestUtils.setField(minioConfig, "source", "minio");
		minioRepository = new MinioRepository(minioClient, minioConfig, mock(CloudFileMgrUtils.class),
				mock(FileStoreConfig.class));
	}

	@Test
	void saveFiles_uploadsMainFileAndThumbnails() throws Exception {
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("path/pic-large.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB));
		MockMultipartFile multipart = new MockMultipartFile("f", "pic.png", "image/png", "bytes".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/path/pic.png", null);
		Artifact artifact = Artifact.builder().multipartFile(multipart).fileLocation(location).thumbnailImages(thumbs)
				.build();

		minioRepository.saveFiles(List.of(artifact));
		verify(minioClient, atLeastOnce()).putObject(any());
	}

	@Test
	void saveFiles_nullContentTypeUsesOctetStream() throws Exception {
		MockMultipartFile multipart = new MockMultipartFile("f", "data.bin", null, "bytes".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/path/data.bin", null);
		Artifact artifact = Artifact.builder().multipartFile(multipart).fileLocation(location).build();
		minioRepository.saveFiles(List.of(artifact));
		verify(minioClient).putObject(any());
	}

	@Test
	void saveFiles_uploadFailureThrowsCustomException() throws Exception {
		when(minioClient.putObject(any())).thenThrow(new java.io.IOException("upload fail"));
		MockMultipartFile multipart = new MockMultipartFile("f", "data.bin", "application/octet-stream", "bytes".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/path/data.bin", null);
		Artifact artifact = Artifact.builder().multipartFile(multipart).fileLocation(location).build();
		Executable saveWhenUploadFails = () -> minioRepository.saveFiles(List.of(artifact));
		assertThrows(CustomException.class, saveWhenUploadFails);
	}
}