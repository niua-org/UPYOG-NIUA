package org.egov.filestore.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.repository.AzureClientFacade;
import org.egov.filestore.repository.impl.AzureBlobStorageImpl;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.filestore.repository.impl.minio.MinioConfig;
import org.egov.filestore.repository.impl.minio.MinioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.microsoft.azure.storage.blob.CloudBlobClient;

import io.minio.MinioClient;

class CloudFilesManagerTest {

	@Test
	void minioClient_saveFilesThroughCloudFilesManagerInterface() throws Exception {
		MinioClient minioClient = mock(MinioClient.class);
		MinioConfig minioConfig = new MinioConfig();
		ReflectionTestUtils.setField(minioConfig, "bucketName", "bucket");
		ReflectionTestUtils.setField(minioConfig, "source", "minio");
		CloudFilesManager manager = new MinioRepository(minioClient, minioConfig, mock(CloudFileMgrUtils.class),
				mock(FileStoreConfig.class));

		MockMultipartFile multipart = new MockMultipartFile("f", "note.txt", "text/plain", "hi".getBytes());
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "bucket/note.txt", "minio");
		Artifact artifact = Artifact.builder().multipartFile(multipart).fileLocation(location).build();

		manager.saveFiles(List.of(artifact));
		verify(minioClient).putObject(any());
	}

	@Test
	void azureClient_getFilesThroughCloudFilesManagerInterface() {
		AzureClientFacade azureFacade = mock(AzureClientFacade.class);
		CloudBlobClient cloudBlobClient = mock(CloudBlobClient.class);
		when(azureFacade.getAzureClient()).thenReturn(cloudBlobClient);
		CloudFileMgrUtils util = mock(CloudFileMgrUtils.class);
		FileStoreConfig fileStoreConfig = mock(FileStoreConfig.class);
		when(util.isFileAnImage("tenant/mod/doc.pdf")).thenReturn(false);
		when(util.generateSASToken(eq(cloudBlobClient), eq("tenant/mod/doc.pdf"))).thenReturn("sig=test");

		AzureBlobStorageImpl azure = new AzureBlobStorageImpl(azureFacade, util, fileStoreConfig);
		ReflectionTestUtils.setField(azure, "azureBlobStorageHost", "https://$accountName.blob.core.windows.net");
		ReflectionTestUtils.setField(azure, "azureAccountName", "account");
		CloudFilesManager manager = azure;

		org.egov.filestore.persistence.entity.Artifact persisted = org.egov.filestore.persistence.entity.Artifact
				.builder().fileStoreId("fs-1").fileName("tenant/mod/doc.pdf").fileSource("AzureBlobStorage").build();

		Map<String, String> urls = manager.getFiles(List.of(persisted));
		assertNotNull(urls);
		assertEquals(true, urls.get("fs-1").contains("sig=test"));
	}
}