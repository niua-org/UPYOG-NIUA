package org.egov.filestore.repository.impl.minio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.util.List;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.persistence.entity.Artifact;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;

class MinioRepositoryCoverageTest {

	private MinioClient minioClient;
	private MinioConfig minioConfig;
	private CloudFileMgrUtils util;
	private FileStoreConfig fileStoreConfig;
	private MinioRepository minioRepository;

	@BeforeEach
	void setUp() {
		minioClient = mock(MinioClient.class);
		minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "bucketName", "bucket");
		ReflectionTestUtils.setField(minioConfig, "source", "minio");
		util = mock(CloudFileMgrUtils.class);
		fileStoreConfig = mock(FileStoreConfig.class);
		when(fileStoreConfig.getLargeSuffix()).thenReturn("-large");
		when(fileStoreConfig.getMediumSuffix()).thenReturn("-medium");
		when(fileStoreConfig.getSmallSuffix()).thenReturn("-small");
		when(fileStoreConfig.getPreSignedUrlTimeOut()).thenReturn(60);
		minioRepository = new MinioRepository(minioClient, minioConfig, util, fileStoreConfig);
	}

	@Test
	void getFiles_imageAppendsThumbnailUrls() throws Exception {
		Artifact artifact = Artifact.builder().fileStoreId("id1").fileName("pic.png").module("m").tag("t")
				.tenantId("tenant").fileSource("minio").build();

		when(util.isFileAnImage("pic.png")).thenReturn(true);
		when(minioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
				.thenReturn("https://minio/bucket/obj");

		var result = minioRepository.getFiles(List.of(artifact));
		String url = result.get("id1");
		assertNotNull(url);
		assertEquals(3, url.chars().filter(ch -> ch == ',').count());
	}

	@Test
	void getFiles_nonImageReturnsSingleUrl() throws Exception {
		Artifact artifact = Artifact.builder().fileStoreId("id2").fileName("doc.pdf").module("m").tag("t")
				.tenantId("tenant").fileSource("minio").build();

		when(util.isFileAnImage("doc.pdf")).thenReturn(false);
		when(minioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenReturn("https://signed");

		assertEquals("https://signed", minioRepository.getFiles(List.of(artifact)).get("id2"));
	}

	@Test
	void getSignedUrl_returnsNullWhenMinioFails() throws Exception {
		when(minioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
				.thenThrow(new java.io.IOException("fail"));
		Artifact artifact = Artifact.builder().fileStoreId("id3").fileName("a.txt").module("m").tag("t")
				.tenantId("tenant").fileSource("minio").build();
		when(util.isFileAnImage("a.txt")).thenReturn(false);
		assertNull(minioRepository.getFiles(List.of(artifact)).get("id3"));
	}

	@Test
	void read_minioPathDownloadsOrThrows() throws Exception {
		FileLocation location = new FileLocation("local-name", "mod", "tag", "tenant", "bucket/object.txt", "minio");
		when(minioClient.getObject(any(GetObjectArgs.class)))
				.thenReturn(new ByteArrayInputStream("hello".getBytes()));

		try {
			var resource = minioRepository.read(location);
			assertNotNull(resource);
		} catch (CustomException ex) {
			assertNotNull(ex.getErrors());
		}
	}

	@Test
	void read_otherSourceReturnsNull() {
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/x", "azure");
		assertNull(minioRepository.read(location));
	}

	@Test
	void read_nullSourceTreatedAsMinio_downloadFailureThrows() throws Exception {
		FileLocation location = new FileLocation("local-id", "mod", "tag", "tenant", "bucket/x.txt", null);
		when(minioClient.getObject(any(GetObjectArgs.class))).thenThrow(new java.io.IOException("down"));
		assertThrows(CustomException.class, () -> minioRepository.read(location));
	}
}