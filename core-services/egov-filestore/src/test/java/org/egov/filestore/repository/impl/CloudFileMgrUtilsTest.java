package org.egov.filestore.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.microsoft.azure.storage.blob.CloudBlobClient;
import com.microsoft.azure.storage.blob.CloudBlobContainer;
import com.microsoft.azure.storage.blob.CloudBlockBlob;

class CloudFileMgrUtilsTest {

	private static final byte[] TINY_PNG = Base64.getDecoder().decode(
			"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

	private FileStoreConfig fileStoreConfig;
	private CloudFileMgrUtils cloudFileMgrUtils;

	@BeforeEach
	void setUp() {
		fileStoreConfig = new FileStoreConfig();
		ReflectionTestUtils.setField(fileStoreConfig, "smallWidth", 50);
		ReflectionTestUtils.setField(fileStoreConfig, "mediumWidth", 100);
		ReflectionTestUtils.setField(fileStoreConfig, "largeWidth", 200);
		ReflectionTestUtils.setField(fileStoreConfig, "smallSuffix", "-small");
		ReflectionTestUtils.setField(fileStoreConfig, "mediumSuffix", "-medium");
		ReflectionTestUtils.setField(fileStoreConfig, "largeSuffix", "-large");
		ReflectionTestUtils.setField(fileStoreConfig, "imageFormats", Arrays.asList("png", "jpg", "jpeg"));
		cloudFileMgrUtils = new CloudFileMgrUtils(fileStoreConfig);
		ReflectionTestUtils.setField(cloudFileMgrUtils, "azureSASExpiryinSecs", 3600);
	}

	@Test
	void createVersionsOfImage_producesThreeThumbnails() throws Exception {
		try (InputStream is = new ByteArrayInputStream(TINY_PNG)) {
			Map<String, ?> versions = cloudFileMgrUtils.createVersionsOfImage(is, "photo.png");
			assertEquals(3, versions.size());
			assertTrue(versions.keySet().stream().anyMatch(k -> k.contains("-large")));
			assertTrue(versions.keySet().stream().anyMatch(k -> k.contains("-medium")));
			assertTrue(versions.keySet().stream().anyMatch(k -> k.contains("-small")));
		}
	}

	@Test
	void createVersionsOfImage_unreadableImageReturnsEmptyMap() throws Exception {
		byte[] notAnImage = "not-image-data".getBytes();
		try (InputStream is = new ByteArrayInputStream(notAnImage)) {
			assertTrue(cloudFileMgrUtils.createVersionsOfImage(is, "bad.png").isEmpty());
		}
	}

	@Test
	void createVersionsOfImage_corruptStreamReturnsEmptyMap() {
		InputStream broken = new InputStream() {
			@Override
			public int read() {
				throw new RuntimeException("boom");
			}
		};
		assertTrue(cloudFileMgrUtils.createVersionsOfImage(broken, "photo.png").isEmpty());
	}

	@Test
	void isFileAnImage_recognizesConfiguredExtensions() {
		assertTrue(cloudFileMgrUtils.isFileAnImage("folder/photo.png"));
		assertFalse(cloudFileMgrUtils.isFileAnImage("folder/doc.pdf"));
		assertFalse(cloudFileMgrUtils.isFileAnImage("noextension"));
	}

	@Test
	void generateSASToken_buildsTokenFromBlobClient() throws Exception {
		CloudBlobClient client = mock(CloudBlobClient.class);
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		CloudBlockBlob blob = mock(CloudBlockBlob.class);
		when(client.getContainerReference("container")).thenReturn(container);
		when(container.getBlobReferenceFromServer("path/to/file.png")).thenReturn(blob);
		when(blob.generateSharedAccessSignature(any(), any())).thenReturn("sig=abc");

		String token = cloudFileMgrUtils.generateSASToken(client, "container/path/to/file.png");
		assertEquals("sig=abc", token);
	}

	@Test
	void generateSASToken_returnsNullOnFailure() throws Exception {
		CloudBlobClient client = mock(CloudBlobClient.class);
		when(client.getContainerReference(anyString())).thenThrow(new RuntimeException("fail"));
		assertEquals(null, cloudFileMgrUtils.generateSASToken(client, "container/file.png"));
	}
}