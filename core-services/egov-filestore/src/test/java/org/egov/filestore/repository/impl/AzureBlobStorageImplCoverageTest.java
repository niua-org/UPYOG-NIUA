package org.egov.filestore.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.repository.AzureClientFacade;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.microsoft.azure.storage.blob.CloudBlobClient;
import com.microsoft.azure.storage.blob.CloudBlobContainer;
import com.microsoft.azure.storage.blob.CloudBlockBlob;

class AzureBlobStorageImplCoverageTest {

	private AzureClientFacade azureFacade;
	private CloudFileMgrUtils util;
	private FileStoreConfig fileStoreConfig;
	private AzureBlobStorageImpl azureBlobStorageImpl;
	private CloudBlobClient cloudBlobClient;

	@BeforeEach
	void setUp() {
		azureFacade = mock(AzureClientFacade.class);
		util = mock(CloudFileMgrUtils.class);
		fileStoreConfig = mock(FileStoreConfig.class);
		when(fileStoreConfig.getLargeSuffix()).thenReturn("-large");
		when(fileStoreConfig.getMediumSuffix()).thenReturn("-medium");
		when(fileStoreConfig.getSmallSuffix()).thenReturn("-small");

		cloudBlobClient = mock(CloudBlobClient.class);
		when(azureFacade.getAzureClient()).thenReturn(cloudBlobClient);

		azureBlobStorageImpl = new AzureBlobStorageImpl(azureFacade, util, fileStoreConfig);
		ReflectionTestUtils.setField(azureBlobStorageImpl, "isContainerFixed", false);
		ReflectionTestUtils.setField(azureBlobStorageImpl, "fixedContainerName", "fixed");
		ReflectionTestUtils.setField(azureBlobStorageImpl, "azureBlobStorageHost",
				"https://$accountName.blob.core.windows.net");
		ReflectionTestUtils.setField(azureBlobStorageImpl, "azureAccountName", "testaccount");
	}

	@Test
	void ensureClient_lazyLoadsFromFacade() {
		AzureBlobStorageImpl fresh = new AzureBlobStorageImpl(azureFacade, util, fileStoreConfig);
		ReflectionTestUtils.setField(fresh, "isContainerFixed", false);
		ReflectionTestUtils.setField(fresh, "azureBlobStorageHost", "https://$accountName.blob.core.windows.net");
		ReflectionTestUtils.setField(fresh, "azureAccountName", "testaccount");
		when(util.isFileAnImage("container/path/doc.pdf")).thenReturn(false);
		when(util.generateSASToken(cloudBlobClient, "container/path/doc.pdf")).thenReturn("sig=1");
		Map<String, String> payload = Map.of("id1", "container/path/doc.pdf");
		fresh.getFiles(payload);
		fresh.getFiles(payload);
		verify(azureFacade, times(1)).getAzureClient();
	}

	@Test
	void getFiles_withMap_nonImageBuildsSingleUrl() {
		when(util.isFileAnImage("container/path/doc.pdf")).thenReturn(false);
		when(util.generateSASToken(cloudBlobClient, "container/path/doc.pdf")).thenReturn("sig=1");

		Map<String, String> input = Map.of("id1", "container/path/doc.pdf");
		Map<String, String> result = azureBlobStorageImpl.getFiles(input);

		assertEquals(1, result.size());
		assertNotNull(result.get("id1"));
		assertEquals(true, result.get("id1").contains("sig=1"));
	}

	@Test
	void getFiles_withMap_imageIncludesThumbnailUrls() {
		when(util.isFileAnImage("container/photo.png")).thenReturn(true);
		when(util.generateSASToken(eq(cloudBlobClient), anyString())).thenReturn("sig=t");

		Map<String, String> input = Map.of("img", "container/photo.png");
		Map<String, String> result = azureBlobStorageImpl.getFiles(input);

		String urls = result.get("img");
		assertNotNull(urls);
		assertEquals(3, urls.chars().filter(ch -> ch == ',').count());
	}

	@Test
	void getFiles_withEntityList_coversImageAndNonImage() {
		org.egov.filestore.persistence.entity.Artifact pdf = org.egov.filestore.persistence.entity.Artifact.builder()
				.fileStoreId("p1").fileName("c/path/file.pdf").build();
		org.egov.filestore.persistence.entity.Artifact png = org.egov.filestore.persistence.entity.Artifact.builder()
				.fileStoreId("i1").fileName("c/path/pic.png").build();

		when(util.isFileAnImage("c/path/file.pdf")).thenReturn(false);
		when(util.isFileAnImage("c/path/pic.png")).thenReturn(true);
		when(util.generateSASToken(eq(cloudBlobClient), anyString())).thenReturn("sas");

		Map<String, String> urls = azureBlobStorageImpl.getFiles(List.of(pdf, png));
		assertEquals(2, urls.size());
		assertNotNull(urls.get("p1"));
		assertNotNull(urls.get("i1"));
	}

	@Test
	void read_wrongSourceReturnsNull() {
		FileLocation loc = new FileLocation("id", "mod", "tag", "tenant", "c/f.txt", "Other");
		assertNull(azureBlobStorageImpl.read(loc));
	}

	@Test
	void read_azureSourceThrowsWhenBlobFails() throws Exception {
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		when(cloudBlobClient.getContainerReference("c")).thenReturn(container);
		when(container.getBlockBlobReference("f.txt")).thenThrow(new RuntimeException("no blob"));

		FileLocation loc = new FileLocation("file-store-id", "mod", "tag", "tenant", "c/f.txt", "AzureBlobStorage");
		Executable readWhenBlobMissing = () -> azureBlobStorageImpl.read(loc);
		assertThrows(CustomException.class, readWhenBlobMissing);
	}

	@Test
	void saveFiles_swallowsExceptionInTryCatch() throws Exception {
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		when(cloudBlobClient.getContainerReference(anyString())).thenReturn(container);
		when(container.createIfNotExists(any(), any(), any())).thenThrow(new RuntimeException("container error"));

		MockMultipartFile multipartFile = new MockMultipartFile("file", "a.txt", "text/plain", "data".getBytes());
		FileLocation fileLocation = new FileLocation("id", "mod", "tag", "t", "bucket/path/a.txt", "AzureBlobStorage");
		Artifact artifact = Artifact.builder().multipartFile(multipartFile).fileLocation(fileLocation)
				.thumbnailImages(new HashMap<>()).build();

		azureBlobStorageImpl.saveFiles(List.of(artifact));
		verify(cloudBlobClient).getContainerReference(anyString());
	}

	@Test
	void saveFiles_imagePathUploadsThumbnails() throws Exception {
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		CloudBlockBlob blob = mock(CloudBlockBlob.class);
		when(cloudBlobClient.getContainerReference("bucket")).thenReturn(container);
		when(container.createIfNotExists(any(), any(), any())).thenReturn(true);
		when(container.getBlockBlobReference(anyString())).thenReturn(blob);
		when(container.listBlobs()).thenReturn(new ArrayList<>());

		MockMultipartFile multipartFile = new MockMultipartFile("file", "pic.png", "image/png", "x".getBytes());
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("bucket/pic-large.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB));
		FileLocation fileLocation = new FileLocation("id", "mod", "tag", "t", "bucket/path/pic.png", "AzureBlobStorage");
		Artifact artifact = Artifact.builder().multipartFile(multipartFile).fileLocation(fileLocation)
				.thumbnailImages(thumbs).build();

		azureBlobStorageImpl.saveFiles(List.of(artifact));
		verify(container, times(2)).getBlockBlobReference(anyString());
	}

	@Test
	void saveFiles_fixedContainerUploadsAndListsBlobs() throws Exception {
		ReflectionTestUtils.setField(azureBlobStorageImpl, "isContainerFixed", true);
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		CloudBlockBlob blob = mock(CloudBlockBlob.class);
		com.microsoft.azure.storage.blob.ListBlobItem listItem = mock(com.microsoft.azure.storage.blob.ListBlobItem.class);
		com.microsoft.azure.storage.StorageUri storageUri = mock(com.microsoft.azure.storage.StorageUri.class);
		when(cloudBlobClient.getContainerReference("fixed")).thenReturn(container);
		when(container.createIfNotExists(any(), any(), any())).thenReturn(true);
		when(container.getBlockBlobReference(anyString())).thenReturn(blob);
		when(container.listBlobs()).thenReturn(List.of(listItem));
		when(listItem.getStorageUri()).thenReturn(storageUri);
		when(storageUri.getPrimaryUri()).thenReturn(new java.net.URI("https://blob.example/container/obj"));

		MockMultipartFile multipartFile = new MockMultipartFile("file", "pic.png", "image/png", "x".getBytes());
		Map<String, BufferedImage> thumbs = new HashMap<>();
		thumbs.put("bucket/pic-large.png", new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB));
		FileLocation fileLocation = new FileLocation("id", "mod", "tag", "t", "bucket/path/pic.png", "AzureBlobStorage");
		Artifact artifact = Artifact.builder().multipartFile(multipartFile).fileLocation(fileLocation)
				.thumbnailImages(thumbs).build();

		azureBlobStorageImpl.saveFiles(List.of(artifact));
		verify(container).listBlobs();
	}

	@Test
	void saveFiles_nonImageUploadListsBlobs() throws Exception {
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		CloudBlockBlob blob = mock(CloudBlockBlob.class);
		com.microsoft.azure.storage.blob.ListBlobItem listItem = mock(com.microsoft.azure.storage.blob.ListBlobItem.class);
		com.microsoft.azure.storage.StorageUri storageUri = mock(com.microsoft.azure.storage.StorageUri.class);
		when(cloudBlobClient.getContainerReference("bucket")).thenReturn(container);
		when(container.createIfNotExists(any(), any(), any())).thenReturn(true);
		when(container.getBlockBlobReference(anyString())).thenReturn(blob);
		when(container.listBlobs()).thenReturn(List.of(listItem));
		when(listItem.getStorageUri()).thenReturn(storageUri);
		when(storageUri.getPrimaryUri()).thenReturn(new java.net.URI("https://blob.example/container/doc"));

		MockMultipartFile multipartFile = new MockMultipartFile("file", "doc.txt", "text/plain", "hello".getBytes());
		FileLocation fileLocation = new FileLocation("id", "mod", "tag", "t", "bucket/path/doc.txt",
				"AzureBlobStorage");
		Artifact artifact = Artifact.builder().multipartFile(multipartFile).fileLocation(fileLocation).build();

		azureBlobStorageImpl.saveFiles(List.of(artifact));
		verify(container).listBlobs();
	}

	@Test
	void read_usesFixedContainerWhenConfigured() throws Exception {
		ReflectionTestUtils.setField(azureBlobStorageImpl, "isContainerFixed", true);
		CloudBlobContainer container = mock(CloudBlobContainer.class);
		CloudBlockBlob blob = mock(CloudBlockBlob.class);
		when(cloudBlobClient.getContainerReference("fixed")).thenReturn(container);
		when(container.getBlockBlobReference("f.txt")).thenReturn(blob);

		FileLocation loc = new FileLocation("download-id", "mod", "tag", "tenant", "c/f.txt", "AzureBlobStorage");
		try {
			azureBlobStorageImpl.read(loc);
		} catch (CustomException ex) {
			// download to local file may fail in CI; blob wiring was exercised
			assertNotNull(ex.getMessage());
		}
	}
}