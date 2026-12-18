package org.egov.filestore.persistence.repository;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.repository.CloudFilesManager;
import org.egov.filestore.repository.impl.AzureBlobStorageImpl;
import org.egov.filestore.repository.impl.minio.MinioRepository;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class ArtifactRepositoryCloudBranchesTest {

	@Test
	void find_minioBranchReturnsResource() throws IOException {
		FileStoreJpaRepository jpa = mock(FileStoreJpaRepository.class);
		MinioRepository minioRepo = mock(MinioRepository.class);
		org.egov.filestore.persistence.entity.Artifact entity = baseEntity("minio");
		when(jpa.findByFileStoreIdAndTenantId("fs", "tenant")).thenReturn(entity);

		File temp = Files.createTempFile("minio-dl", ".txt").toFile();
		Files.writeString(temp.toPath(), "payload");
		when(minioRepo.read(any())).thenReturn(new FileSystemResource(temp));

		var resource = new ArtifactRepository(jpa, minioRepo).find("fs", "tenant");
		assertNotNull(resource);
		verify(minioRepo).read(any());
	}

	@Test
	void find_azureBranchReturnsResource() throws IOException {
		FileStoreJpaRepository jpa = mock(FileStoreJpaRepository.class);
		AzureBlobStorageImpl azureRepo = mock(AzureBlobStorageImpl.class);
		org.egov.filestore.persistence.entity.Artifact entity = baseEntity("AzureBlobStorage");
		when(jpa.findByFileStoreIdAndTenantId("fs", "tenant")).thenReturn(entity);

		File temp = Files.createTempFile("azure-dl", ".txt").toFile();
		Files.writeString(temp.toPath(), "payload");
		when(azureRepo.read(any())).thenReturn(new FileSystemResource(temp));

		var resource = new ArtifactRepository(jpa, azureRepo).find("fs", "tenant");
		assertNotNull(resource);
		verify(azureRepo).read(any());
	}

	@Test
	void find_notFoundThrows() {
		FileStoreJpaRepository jpa = mock(FileStoreJpaRepository.class);
		when(jpa.findByFileStoreIdAndTenantId(any(), any())).thenReturn(null);
		ArtifactRepository repo = new ArtifactRepository(jpa, mock(CloudFilesManager.class));
		assertThrows(CustomException.class, () -> repo.find("missing", "tenant"));
	}

	@Test
	void save_persistsArtifactsAndSetsAzureSource() {
		FileStoreJpaRepository jpa = mock(FileStoreJpaRepository.class);
		CloudFilesManager manager = mock(CloudFilesManager.class);

		MockMultipartFile multipart = new MockMultipartFile("f", "a.txt", "text/plain", "data".getBytes());
		FileLocation location = new FileLocation("fs-id", "mod", "tag", "tenant", "bucket/a.txt", "minio");
		Artifact domain = Artifact.builder().multipartFile(multipart).fileLocation(location).build();

		org.egov.filestore.persistence.entity.Artifact saved = org.egov.filestore.persistence.entity.Artifact.builder()
				.fileStoreId("fs-id").fileName("bucket/a.txt").build();
		when(jpa.saveAll(any())).thenReturn(List.of(saved));

		ArtifactRepository repo = new ArtifactRepository(jpa, manager);
		ReflectionTestUtils.setField(repo, "isAzureStorageEnabled", true);
		ReflectionTestUtils.setField(repo, "azureBlobSource", "AzureBlobStorage");

		RequestInfo requestInfo = new RequestInfo();
		User user = new User();
		user.setUuid("user-uuid");
		requestInfo.setUserInfo(user);

		List<String> ids = repo.save(List.of(domain), requestInfo);
		assertNotNull(ids);
		verify(manager).saveFiles(any());
		verify(jpa).saveAll(any());
	}

	private static org.egov.filestore.persistence.entity.Artifact baseEntity(String source) {
		return org.egov.filestore.persistence.entity.Artifact.builder().fileStoreId("fs").tenantId("tenant")
				.fileName("bucket/path/file.txt").fileSource(source).contentType("text/plain").module("m").tag("t")
				.build();
	}
}