package org.egov.filestore.persistence.repository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.domain.model.FileInfo;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.domain.model.Resource;
import org.egov.filestore.persistence.entity.Artifact;
import org.egov.filestore.repository.CloudFilesManager;
import org.egov.filestore.repository.impl.AzureBlobStorageImpl;
import org.egov.filestore.repository.impl.minio.MinioRepository;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ArtifactRepository {

	private final FileStoreJpaRepository fileStoreJpaRepository;
	private final CloudFilesManager cloudFilesManager;

	@Value("${isAzureStorageEnabled}")
	private Boolean isAzureStorageEnabled;

	@Value("${source.azure.blob}")
	private String azureBlobSource;

	public ArtifactRepository(FileStoreJpaRepository fileStoreJpaRepository, CloudFilesManager cloudFilesManager) {
		this.fileStoreJpaRepository = fileStoreJpaRepository;
		this.cloudFilesManager = cloudFilesManager;
	}

	public List<String> save(List<org.egov.filestore.domain.model.Artifact> artifacts, RequestInfo requestInfo) {
		cloudFilesManager.saveFiles(artifacts);
		List<Artifact> artifactEntities = new ArrayList<>();
		artifacts.forEach(artifact -> artifactEntities.add(mapToEntity(artifact, requestInfo)));
		return fileStoreJpaRepository.saveAll(artifactEntities).stream().map(Artifact::getFileStoreId).toList();
	}

	private Artifact mapToEntity(org.egov.filestore.domain.model.Artifact artifact, RequestInfo requestInfo) {

		FileLocation fileLocation = artifact.getFileLocation();
		Artifact entityArtifact = Artifact.builder().fileStoreId(fileLocation.getFileStoreId())
				.fileName(fileLocation.getFileName()).contentType(artifact.getMultipartFile().getContentType())
				.module(fileLocation.getModule()).tag(fileLocation.getTag()).tenantId(fileLocation.getTenantId())
				.fileSource(fileLocation.getFileSource()).build();
		if (requestInfo != null && requestInfo.getUserInfo() != null) {
			String userUuid = requestInfo.getUserInfo().getUuid();
			long now = System.currentTimeMillis();
			entityArtifact.setCreatedBy(userUuid);
			entityArtifact.setLastModifiedBy(userUuid);
			entityArtifact.setCreatedTime(now);
			entityArtifact.setLastModifiedTime(now);
		}
		if (Boolean.TRUE.equals(isAzureStorageEnabled)) {
			entityArtifact.setFileSource(azureBlobSource);
		}

		return entityArtifact;
	}

	public Resource find(String fileStoreId, String tenantId) throws IOException {
		Artifact artifact = fileStoreJpaRepository.findByFileStoreIdAndTenantId(fileStoreId, tenantId);
		if (artifact == null) {
			throw new CustomException("NOT_FOUND", "Invalid filestoreid or tenantid");
		}

		org.springframework.core.io.Resource resource = null;

		if (artifact.getFileLocation().getFileSource().equals("minio")) {
			MinioRepository repo = (MinioRepository) cloudFilesManager;
			resource = repo.read(artifact.getFileLocation());
		} else if (artifact.getFileLocation().getFileSource().equals("AzureBlobStorage")) {
			AzureBlobStorageImpl repo = (AzureBlobStorageImpl) cloudFilesManager;
			resource = repo.read(artifact.getFileLocation());
		}

		if (resource != null) {
			return new Resource(artifact.getContentType(), artifact.getFileName(), resource, artifact.getTenantId(),
					"" + resource.getFile().length() + " bytes");
		}
		return null;
	}

	public List<FileInfo> findByTag(String tag, String tenantId) {
		return fileStoreJpaRepository.findByTagAndTenantId(tag, tenantId).stream().map(this::mapArtifactToFileInfo)
				.toList();
	}

	private FileInfo mapArtifactToFileInfo(Artifact artifact) {
		FileLocation fileLocation = new FileLocation(artifact.getFileStoreId(), artifact.getModule(), artifact.getTag(),
				artifact.getTenantId(), artifact.getFileName(), artifact.getFileSource());

		return new FileInfo(artifact.getContentType(), fileLocation, artifact.getTenantId());
	}

	public List<Artifact> getByTenantIdAndFileStoreIdList(String tenantId, List<String> fileStoreIds) {
		return fileStoreJpaRepository.findByTenantIdAndFileStoreIdList(tenantId, fileStoreIds);
	}
}