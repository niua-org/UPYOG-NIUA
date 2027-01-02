package org.egov.filestore.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.persistence.repository.ArtifactRepository;
import org.egov.filestore.repository.CloudFilesManager;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.filestore.repository.impl.minio.MinioConfig;
import org.egov.filestore.validator.StorageValidator;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

class StorageServiceCoverageTest {

	private static final byte[] TINY_PNG = Base64.getDecoder().decode(
			"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

	private ArtifactRepository artifactRepository;
	private StorageValidator storageValidator;
	private CloudFileMgrUtils util;
	private CloudFilesManager cloudFilesManager;
	private StorageService storageService;

	@BeforeEach
	void setUp() {
		artifactRepository = mock(ArtifactRepository.class);
		storageValidator = mock(StorageValidator.class);
		util = mock(CloudFileMgrUtils.class);
		cloudFilesManager = mock(CloudFilesManager.class);
		FileStoreConfig fileStoreConfig = new FileStoreConfig();
		ReflectionTestUtils.setField(fileStoreConfig, "imageCharsetType", "UTF-8");
		ReflectionTestUtils.setField(fileStoreConfig, "imageFormats", List.of("png", "jpg"));
		FileStoreConfig configs = new FileStoreConfig();
		ReflectionTestUtils.setField(configs, "imageCharsetType", "UTF-8");
		MinioConfig minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "bucketName", "egov-fs");
		storageService = new StorageService(artifactRepository, new IdGeneratorService(), fileStoreConfig,
				storageValidator, configs, minioConfig, cloudFilesManager, util);
		ReflectionTestUtils.setField(storageService, "filenameLength", 4);
		ReflectionTestUtils.setField(storageService, "useLetters", true);
		ReflectionTestUtils.setField(storageService, "useNumbers", true);
		ReflectionTestUtils.setField(storageService, "timeZone", "");
	}

	@Test
	void save_processesTextFileAndCallsRepository() {
		when(artifactRepository.save(anyList(), any())).thenReturn(List.of("stored-id"));
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
		List<String> ids = storageService.save(List.of(file), "PGR", "t1", "pb.amritsar", new RequestInfo());
		assertEquals(List.of("stored-id"), ids);
		verify(storageValidator).validate(any());
		verify(artifactRepository).save(anyList(), any());
	}

	@Test
	void save_imageFileSetsThumbnails() {
		when(artifactRepository.save(anyList(), any())).thenReturn(List.of("img-id"));
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("thumb.png", new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
		when(util.createVersionsOfImage(any(InputStream.class), anyString())).thenReturn(thumbs);
		MockMultipartFile file = new MockMultipartFile("file", "pic.png", "image/png", TINY_PNG);
		storageService.save(List.of(file), "PGR", null, "pb", new RequestInfo());
		verify(util).createVersionsOfImage(any(InputStream.class), anyString());
	}

	@Test
	void save_ioErrorReadingMultipartThrows() throws IOException {
		MultipartFile broken = mock(MultipartFile.class);
		when(broken.getOriginalFilename()).thenReturn("bad.txt");
		when(broken.getInputStream()).thenThrow(new IOException("read failed"));
		Executable saveBrokenFile = () -> storageService.save(List.of(broken), "PGR", "tag", "tenant",
				new RequestInfo());
		assertThrows(CustomException.class, saveBrokenFile);
	}

	@Test
	void save_thumbnailCreationFailureThrows() {
		doThrow(new RuntimeException("resize failed")).when(util).createVersionsOfImage(any(), anyString());
		MockMultipartFile file = new MockMultipartFile("file", "pic.png", "image/png", TINY_PNG);
		Executable saveWithThumbnailFailure = () -> storageService.save(List.of(file), "PGR", "tag", "tenant",
				new RequestInfo());
		assertThrows(CustomException.class, saveWithThumbnailFailure);
	}

	@Test
	void getUrls_delegatesToCloudFilesManager() {
		org.egov.filestore.persistence.entity.Artifact entity = org.egov.filestore.persistence.entity.Artifact.builder()
				.fileStoreId("fs1").fileName("egov-fs/t/m/d/f.txt").build();
		when(artifactRepository.getByTenantIdAndFileStoreIdList("tenant", List.of("fs1"))).thenReturn(List.of(entity));
		when(cloudFilesManager.getFiles(anyList())).thenReturn(Map.of("fs1", "http://signed"));

		Map<String, String> urls = storageService.getUrls("tenant", List.of("fs1"));
		assertEquals("http://signed", urls.get("fs1"));
	}

	@Test
	void toString_returnsPlaceholder() {
		assertNotNull(storageService.toString());
	}

	@Test
	void save_skipsThumbnailsWhenExtensionNotConfigured() {
		when(artifactRepository.save(anyList(), any())).thenReturn(List.of("id"));
		FileStoreConfig cfg = (FileStoreConfig) ReflectionTestUtils.getField(storageService, "fileStoreConfig");
		ReflectionTestUtils.setField(cfg, "imageFormats", List.of("png"));
		MockMultipartFile jpeg = new MockMultipartFile("file", "photo.jpg", "image/jpeg", TINY_PNG);
		storageService.save(List.of(jpeg), "PGR", "tag", "tenant", new RequestInfo());
		verify(artifactRepository).save(anyList(), any());
	}

	@Test
	void saveMediaFile_nullFileFailsAfterLogging() {
		doThrow(new CustomException("EG_FILESTORE_INVALID_INPUT", "Media file must not be empty")).when(storageValidator)
				.validateMediaFile(any());
		Executable saveNullMedia = () -> storageService.saveMediaFile(null, "PGR", "tag", "tenant", new RequestInfo());
		assertThrows(CustomException.class, saveNullMedia);
	}

	@Test
	void setThumbnailImages_skipsWhenInnerFormatCheckFails() throws IOException {
		FileStoreConfig cfg = (FileStoreConfig) ReflectionTestUtils.getField(storageService, "fileStoreConfig");
		ReflectionTestUtils.setField(cfg, "imageFormats", List.of("png"));
		MockMultipartFile jpeg = new MockMultipartFile("file", "photo.jpg", "image/jpeg", TINY_PNG);
		org.egov.filestore.domain.model.FileLocation location = new org.egov.filestore.domain.model.FileLocation("id",
				"PGR", "tag", "tenant", "egov-fs/tenant/PGR/Jan/1/photo.jpg", null);
		String content = org.apache.commons.io.IOUtils.toString(jpeg.getInputStream(),
				(java.nio.charset.Charset) java.nio.charset.Charset.forName("UTF-8"));
		org.egov.filestore.domain.model.Artifact artifact = org.egov.filestore.domain.model.Artifact.builder()
				.multipartFile(jpeg).fileLocation(location).fileContentInString(content).build();
		ReflectionTestUtils.invokeMethod(storageService, "setThumbnailImages", artifact);
		verify(util, never()).createVersionsOfImage(any(), anyString());
	}

	@Test
	void save_usesConfiguredTimeZoneForFolderPath() {
		when(artifactRepository.save(anyList(), any())).thenReturn(List.of("id"));
		ReflectionTestUtils.setField(storageService, "timeZone", "UTC");
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
		storageService.save(List.of(file), "PGR", "tag", "tenant", new RequestInfo());
		verify(artifactRepository).save(anyList(), any());
	}
}