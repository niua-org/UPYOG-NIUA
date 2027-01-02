package org.egov.filestore.repository.impl;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.tracer.model.CustomException;
import org.imgscalr.Scalr;
import org.imgscalr.Scalr.Method;
import org.imgscalr.Scalr.Mode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.microsoft.azure.storage.blob.CloudBlobClient;
import com.microsoft.azure.storage.blob.CloudBlobContainer;
import com.microsoft.azure.storage.blob.CloudBlockBlob;
import com.microsoft.azure.storage.blob.SharedAccessBlobPolicy;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class CloudFileMgrUtils {

	private final FileStoreConfig fileStoreConfig;

	@Value("${azure.sas.expiry.time.in.secs}")
	private Integer azureSASExpiryinSecs;

	public CloudFileMgrUtils(FileStoreConfig fileStoreConfig) {
		this.fileStoreConfig = fileStoreConfig;
	}

	public Map<String, BufferedImage> createVersionsOfImage(InputStream inputStream, String fileName) {

		Map<String, BufferedImage> mapOfImagesAndPaths = new HashMap<>();
		BufferedImage largeImage = null;
		BufferedImage mediumImg = null;
		BufferedImage smallImg = null;
		try {

			BufferedImage originalImage = ImageIO.read(inputStream);

			if (null == originalImage) {

				Map<String, String> map = new HashMap<>();
				map.put("Image Source Unavailable", "Image File present in upload request is Invalid/Not Readable");
				throw new CustomException(map);
			}

			largeImage = Scalr.resize(originalImage, Method.QUALITY, Mode.AUTOMATIC, fileStoreConfig.getLargeWidth(),
					null, Scalr.OP_ANTIALIAS);
			mediumImg = Scalr.resize(originalImage, Method.QUALITY, Mode.AUTOMATIC, fileStoreConfig.getMediumWidth(),
					null, Scalr.OP_ANTIALIAS);
			smallImg = Scalr.resize(originalImage, Method.QUALITY, Mode.AUTOMATIC, fileStoreConfig.getSmallWidth(), null,
					Scalr.OP_ANTIALIAS);

			int lastIndex = fileName.length();
			String replaceString = fileName.substring(fileName.lastIndexOf('.'), lastIndex);

			mapOfImagesAndPaths.put(fileName.replace(replaceString, fileStoreConfig.getLargeSuffix() + replaceString),
					largeImage);
			mapOfImagesAndPaths.put(fileName.replace(replaceString, fileStoreConfig.getMediumSuffix() + replaceString),
					mediumImg);
			mapOfImagesAndPaths.put(fileName.replace(replaceString, fileStoreConfig.getSmallSuffix() + replaceString),
					smallImg);

			log.info("Different versions of the image created!");
		} catch (Exception e) {
			log.error("Error while creating different versions of the image: ", e);
		} finally {
			if (largeImage != null) {
				largeImage.flush();
			}
			if (mediumImg != null) {
				mediumImg.flush();
			}
			if (smallImg != null) {
				smallImg.flush();
			}
		}

		return mapOfImagesAndPaths;
	}

	public String generateSASToken(CloudBlobClient azureBlobClient, String absolutePath) {
		String sasUrl = null;
		try {
			int index = absolutePath.indexOf('/');
			String containerName = absolutePath.substring(0, index);
			String fileNameWithPath = absolutePath.substring(index + 1, absolutePath.length());
			CloudBlobContainer container = azureBlobClient.getContainerReference(containerName);
			CloudBlockBlob blob = (CloudBlockBlob) container.getBlobReferenceFromServer(fileNameWithPath);
			SharedAccessBlobPolicy sasConstraints = new SharedAccessBlobPolicy();
			long now = Instant.now().toEpochMilli();
			// Azure SDK still expects java.util.Date; derive instants via java.time (Sonar java:S2143).
			sasConstraints.setSharedAccessStartTime(Date.from(Instant.ofEpochMilli(now)));
			sasConstraints.setSharedAccessExpiryTime(
					Date.from(Instant.ofEpochMilli(now + (azureSASExpiryinSecs * 1000L))));
			sasConstraints.setPermissionsFromString("r");
			sasUrl = blob.generateSharedAccessSignature(sasConstraints, null);
		} catch (Exception e) {
			log.error("Error while generating sas token: ", e);
		}
		return sasUrl;
	}

	public Boolean isFileAnImage(String filePath) {
		Boolean isFileAnImage = false;
		if (filePath.split("\\.").length > 1) {
			String extension = filePath.substring(filePath.lastIndexOf('.') + 1, filePath.length());
			if (fileStoreConfig.getImageFormats().contains(extension)) {
				isFileAnImage = true;
			}
		}
		return isFileAnImage;
	}

}