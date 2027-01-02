package org.egov.filestore.repository.impl.minio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.security.InvalidKeyException;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.persistence.entity.Artifact;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;

import io.minio.MinioClient;

class MinioRepositoryRemainingCoverageTest {

	private MinioClient minioClient;
	private MinioRepository minioRepository;
	private CloudFileMgrUtils util;

	@BeforeEach
	void setUp() {
		minioClient = mock(MinioClient.class);
		MinioConfig minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "bucketName", "bucket");
		ReflectionTestUtils.setField(minioConfig, "source", "minio");
		util = mock(CloudFileMgrUtils.class);
		FileStoreConfig fileStoreConfig = mock(FileStoreConfig.class);
		when(fileStoreConfig.getLargeSuffix()).thenReturn("-large");
		when(fileStoreConfig.getMediumSuffix()).thenReturn("-medium");
		when(fileStoreConfig.getSmallSuffix()).thenReturn("-small");
		when(fileStoreConfig.getPreSignedUrlTimeOut()).thenReturn(120);
		minioRepository = new MinioRepository(minioClient, minioConfig, util, fileStoreConfig);
	}

	@Test
	void getFiles_thumbnailSigningFailureKeepsBaseUrl() {
		Artifact artifact = Artifact.builder().fileStoreId("id").fileName("bucket/photo.png").fileSource("minio")
				.build();
		when(util.isFileAnImage("bucket/photo.png")).thenReturn(true);
		MinioRepository spyRepo = spy(minioRepository);
		AtomicInteger signedUrlCalls = new AtomicInteger();
		doAnswer(invocation -> {
			if (signedUrlCalls.incrementAndGet() > 1) {
				throw new InvalidKeyException("thumb");
			}
			return "https://base";
		}).when(spyRepo).getSignedUrl(anyString());

		assertEquals("https://base", spyRepo.getFiles(List.of(artifact)).get("id"));
	}

	@Test
	// Mockito stubs MinioClient.putObject, which declares checked MinIO exceptions (Sonar S1130).
	void saveFiles_thumbnailStreamPushFailureThrowsCustomException() throws Exception {
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("path/pic-large.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB));
		MockMultipartFile multipart = new MockMultipartFile("f", "pic.png", "image/png", "bytes".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/path/pic.png", null);
		org.egov.filestore.domain.model.Artifact artifact = org.egov.filestore.domain.model.Artifact.builder()
				.multipartFile(multipart).fileLocation(location).thumbnailImages(thumbs).build();

		when(minioClient.putObject(any())).thenAnswer(invocation -> null)
				.thenThrow(new java.io.IOException("stream push fail"));
		Executable saveWhenStreamPushFails = () -> minioRepository.saveFiles(List.of(artifact));
		assertThrows(CustomException.class, saveWhenStreamPushFails);
	}

	@Test
	void saveFiles_imageWriteFailureThrowsCustomUploadException() {
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("path/pic-large.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB));
		MockMultipartFile multipart = new MockMultipartFile("f", "pic.png", "image/png", "bytes".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/path/pic.png", null);
		org.egov.filestore.domain.model.Artifact artifact = org.egov.filestore.domain.model.Artifact.builder()
				.multipartFile(multipart).fileLocation(location).thumbnailImages(thumbs).build();

		try (var mockedImageIo = mockStatic(ImageIO.class)) {
			mockedImageIo.when(() -> ImageIO.write(any(BufferedImage.class), anyString(), any(OutputStream.class)))
					.thenThrow(new IOException("cannot encode"));
			Executable saveWhenImageWriteFails = () -> minioRepository.saveFiles(List.of(artifact));
			assertThrows(CustomException.class, saveWhenImageWriteFails);
		}
	}
}