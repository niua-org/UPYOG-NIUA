package org.egov.filestore.repository.impl;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.commons.io.FilenameUtils;
import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.repository.AzureClientFacade;
import org.egov.filestore.repository.CloudFilesManager;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.microsoft.azure.storage.OperationContext;
import com.microsoft.azure.storage.blob.BlobContainerPublicAccessType;
import com.microsoft.azure.storage.blob.BlobRequestOptions;
import com.microsoft.azure.storage.blob.CloudBlobClient;
import com.microsoft.azure.storage.blob.CloudBlobContainer;
import com.microsoft.azure.storage.blob.CloudBlockBlob;
import com.microsoft.azure.storage.blob.ListBlobItem;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@ConditionalOnProperty(value = "isAzureStorageEnabled", havingValue = "true")
public class AzureBlobStorageImpl implements CloudFilesManager {

	private CloudBlobClient azureBlobClient;

	private final AzureClientFacade azureFacade;
	private final CloudFileMgrUtils util;
	private final FileStoreConfig fileStoreConfig;

	@Value("${is.container.fixed}")
	private Boolean isContainerFixed;

	@Value("${fixed.container.name}")
	private String fixedContainerName;

	@Value("${azure.blob.host}")
	private String azureBlobStorageHost;

	@Value("${azure.accountName}")
	private String azureAccountName;

	public AzureBlobStorageImpl(AzureClientFacade azureFacade, CloudFileMgrUtils util, FileStoreConfig fileStoreConfig) {
		this.azureFacade = azureFacade;
		this.util = util;
		this.fileStoreConfig = fileStoreConfig;
	}

	@Override
	public void saveFiles(List<Artifact> artifacts) {
		ensureClient();
		artifacts.forEach(artifact -> {
			CloudBlobContainer container = null;
			String completeName = artifact.getFileLocation().getFileName();
			int index = completeName.indexOf('/');
			String containerName = completeName.substring(0, index);
			String fileNameWithPath = completeName.substring(index + 1, completeName.length());
			try {
				if (Boolean.TRUE.equals(isContainerFixed)) {
					container = azureBlobClient.getContainerReference(fixedContainerName);
				} else {
					container = azureBlobClient.getContainerReference(containerName);
				}
				container.createIfNotExists(BlobContainerPublicAccessType.CONTAINER, new BlobRequestOptions(),
						new OperationContext());

				Long contentLength = artifact.getMultipartFile().getSize();
				BufferedInputStream inputStream = new BufferedInputStream(artifact.getMultipartFile().getInputStream());

				if (artifact.getMultipartFile().getContentType().startsWith("image/")) {
					String extension = FilenameUtils.getExtension(artifact.getMultipartFile().getOriginalFilename());
					Map<String, BufferedImage> mapOfImagesAndPaths = artifact.getThumbnailImages();
					for (Map.Entry<String, BufferedImage> entry : mapOfImagesAndPaths.entrySet()) {
						upload(container, entry.getKey(), null, null, entry.getValue(), extension);
						entry.getValue().flush();
					}
				}
				upload(container, fileNameWithPath, inputStream, contentLength, null, null);

				for (ListBlobItem blobItem : container.listBlobs()) {
					log.info("URI of blob is: {}", blobItem.getStorageUri().getPrimaryUri());
				}
			} catch (Exception e) {
				log.error("Exception while creating the container: ", e);
			}

		});
	}

	public Map<String, String> getFiles(Map<String, String> mapOfIdAndFilePath) {
		ensureClient();
		Map<String, String> mapOfIdAndSASUrls = new HashMap<>();
		for (Map.Entry<String, String> idAndPath : mapOfIdAndFilePath.entrySet()) {
			String id = idAndPath.getKey();
			String path = idAndPath.getValue();
			if (Boolean.TRUE.equals(util.isFileAnImage(path))) {

				StringBuilder url = new StringBuilder();
				String[] imageFormats = { fileStoreConfig.getLargeSuffix(), fileStoreConfig.getMediumSuffix(),
						fileStoreConfig.getSmallSuffix() };
				url.append(getSASURL(path, util.generateSASToken(azureBlobClient, path)));
				String replaceString = path.substring(path.lastIndexOf('.'), path.length());
				for (String format : Arrays.asList(imageFormats)) {
					url.append(",");
					String thumbnailPath = path.replaceAll(replaceString, format + replaceString);
					url.append(getSASURL(thumbnailPath, util.generateSASToken(azureBlobClient, thumbnailPath)));
				}
				mapOfIdAndSASUrls.put(id, url.toString());
			} else {
				mapOfIdAndSASUrls.put(id, getSASURL(path, util.generateSASToken(azureBlobClient, path)));
			}
		}
		return mapOfIdAndSASUrls;
	}

	private String getSASURL(String path, String sasToken) {
		StringBuilder sasURL = new StringBuilder();
		String host = azureBlobStorageHost.replace("$accountName", azureAccountName);
		sasURL.append(host).append("/").append(path).append("?").append(sasToken);
		return sasURL.toString();
	}

	public void upload(CloudBlobContainer container, String completePath, InputStream inputStream, Long contentLength,
			BufferedImage image, String extension) {
		try {
			if (null == inputStream && null != image) {
				ByteArrayOutputStream os = new ByteArrayOutputStream();
				ImageIO.write(image, extension, os);
				CloudBlockBlob blob = container.getBlockBlobReference(completePath);
				blob.upload(new ByteArrayInputStream(os.toByteArray()), 8L * 1024 * 1024);
			} else {
				CloudBlockBlob blob = container.getBlockBlobReference(completePath);
				blob.upload(inputStream, contentLength);
			}

		} catch (Exception e) {
			throw new CustomException("WG_WF_UPLOAD_ERROR", e.getMessage());
		}
	}

	@Override
	public Map<String, String> getFiles(List<org.egov.filestore.persistence.entity.Artifact> artifacts) {
		ensureClient();
		Map<String, String> mapOfIdAndSASUrls = new HashMap<>();
		for (org.egov.filestore.persistence.entity.Artifact artifact : artifacts) {
			if (Boolean.TRUE.equals(util.isFileAnImage(artifact.getFileName()))) {

				StringBuilder url = new StringBuilder();
				String[] imageFormats = { fileStoreConfig.getLargeSuffix(), fileStoreConfig.getMediumSuffix(),
						fileStoreConfig.getSmallSuffix() };
				url.append(getSASURL(artifact.getFileName(), util.generateSASToken(azureBlobClient, artifact.getFileName())));
				String replaceString = artifact.getFileName().substring(artifact.getFileName().lastIndexOf('.'),
						artifact.getFileName().length());
				for (String format : Arrays.asList(imageFormats)) {
					url.append(",");
					String path = artifact.getFileName();
					path = path.replaceAll(replaceString, format + replaceString);
					url.append(getSASURL(path, util.generateSASToken(azureBlobClient, path)));
				}
				mapOfIdAndSASUrls.put(artifact.getFileStoreId(), url.toString());
			} else {
				mapOfIdAndSASUrls.put(artifact.getFileStoreId(),
						getSASURL(artifact.getFileName(), util.generateSASToken(azureBlobClient, artifact.getFileName())));
			}
		}
		return mapOfIdAndSASUrls;
	}

	public Resource read(FileLocation fileLocation) {
		Resource resource = null;
		CloudBlobContainer container = null;
		File f = new File(fileLocation.getFileStoreId());
		ensureClient();
		if (fileLocation.getFileSource().equals("AzureBlobStorage")) {
			try {
				String fileName = fileLocation.getFileName().substring(fileLocation.getFileName().indexOf('/') + 1,
						fileLocation.getFileName().length());
				int index = fileLocation.getFileName().indexOf('/');
				String containerName = fileLocation.getFileName().substring(0, index);
				if (Boolean.TRUE.equals(isContainerFixed)) {
					container = azureBlobClient.getContainerReference(fixedContainerName);
				} else {
					container = azureBlobClient.getContainerReference(containerName);
				}

				CloudBlockBlob blob = container.getBlockBlobReference(fileName);

				blob.download(new FileOutputStream(f.getName()));
			} catch (Exception e) {
				throw new CustomException("WG_WF_READ_ERROR", e.getMessage());
			}
			resource = new FileSystemResource(Paths.get(f.getPath()).toFile());
			return resource;
		}
		return null;
	}

	private void ensureClient() {
		if (azureBlobClient == null) {
			azureBlobClient = azureFacade.getAzureClient();
		}
	}

}