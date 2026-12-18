package org.egov.filestore.repository.impl.minio;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.commons.io.FilenameUtils;
import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.filestore.persistence.entity.Artifact;
import org.egov.filestore.repository.CloudFilesManager;
import org.egov.filestore.repository.impl.CloudFileMgrUtils;
import org.egov.tracer.model.CustomException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.InsufficientDataException;
import io.minio.errors.InternalException;
import io.minio.errors.InvalidBucketNameException;
import io.minio.errors.InvalidExpiresRangeException;
import io.minio.errors.InvalidResponseException;
import io.minio.errors.MinioException;
import io.minio.errors.ServerException;
import io.minio.errors.XmlParserException;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@ConditionalOnProperty(value = "isS3Enabled", havingValue = "true")
public class MinioRepository implements CloudFilesManager {

	private static final String ERROR_IN_CONFIGURATION = "Error in Configuration";

	private final MinioClient minioClient;
	private final MinioConfig minioConfig;
	private final CloudFileMgrUtils util;
	private final FileStoreConfig fileStoreConfig;

	public MinioRepository(MinioClient minioClient, MinioConfig minioConfig, CloudFileMgrUtils util,
			FileStoreConfig fileStoreConfig) {
		this.minioClient = minioClient;
		this.minioConfig = minioConfig;
		this.util = util;
		this.fileStoreConfig = fileStoreConfig;
	}

	@Override
	public void saveFiles(List<org.egov.filestore.domain.model.Artifact> artifacts) {
		artifacts.forEach(artifact -> {
			FileLocation fileLocation = artifact.getFileLocation();
			String completeName = fileLocation.getFileName();
			int index = completeName.indexOf('/');
			String fileNameWithPath = completeName.substring(index + 1, completeName.length());
			push(artifact.getMultipartFile(), fileNameWithPath);

			if (artifact.getThumbnailImages() != null && !artifact.getThumbnailImages().isEmpty()) {
				pushThumbnailImages(artifact);
			}

			fileLocation.setFileSource(minioConfig.getSource());
		});
	}

	private void push(MultipartFile multipartFile, String fileNameWithPath) {
		try (InputStream is = multipartFile.getInputStream()) {
			long contentLength = multipartFile.getSize();

			PutObjectArgs.Builder putObjectArgsBuilder = PutObjectArgs.builder().bucket(minioConfig.getBucketName())
					.object(fileNameWithPath).stream(is, contentLength, 10L * 1024 * 1024)
					.contentType(multipartFile.getContentType() != null ? multipartFile.getContentType()
							: "application/octet-stream");

			minioClient.putObject(putObjectArgsBuilder.build());

			log.debug("Upload Successful");

		} catch (MinioException | InvalidKeyException | IllegalArgumentException | NoSuchAlgorithmException
				| IOException e) {
			log.error("Error occurred: ", e);
			throw new CustomException("EG_FILESTORE_MINIO_UPLOAD_ERROR", ERROR_IN_CONFIGURATION);
		}

	}

	private void push(InputStream is, long contentLength, String contentType, String fileNameWithPath) {
		try (InputStream inputStream = is) {
			PutObjectArgs.Builder putObjectArgsBuilder = PutObjectArgs.builder().bucket(minioConfig.getBucketName())
					.object(fileNameWithPath).stream(inputStream, contentLength, -1).contentType(contentType);
			minioClient.putObject(putObjectArgsBuilder.build());

		} catch (MinioException | InvalidKeyException | IllegalArgumentException | NoSuchAlgorithmException
				| IOException e) {
			log.error("Error occurred: ", e);
			throw new CustomException("EG_FILESTORE_MINIO_UPLOAD_ERROR", ERROR_IN_CONFIGURATION);
		}

	}

	private void pushThumbnailImages(org.egov.filestore.domain.model.Artifact artifact) {

		try {

			for (Map.Entry<String, BufferedImage> entry : artifact.getThumbnailImages().entrySet()) {
				ByteArrayOutputStream os = new ByteArrayOutputStream();
				ImageIO.write(entry.getValue(),
						FilenameUtils.getExtension(artifact.getMultipartFile().getOriginalFilename()), os);
				byte[] byteArray = os.toByteArray();
				try (ByteArrayInputStream imageStream = new ByteArrayInputStream(byteArray)) {
					push(imageStream, byteArray.length, artifact.getMultipartFile().getContentType(), entry.getKey());
				}
				os.flush();
			}

		} catch (Exception ioe) {

			Map<String, String> map = new HashMap<>();
			log.error("Exception while uploading the image: ", ioe);
			map.put("ERROR_MINIO_UPLOAD", "An error has occured while trying to upload image to filestore system .");
			throw new CustomException(map);
		}
	}

	@Override
	public Map<String, String> getFiles(List<Artifact> artifacts) {

		Map<String, String> mapOfIdAndSASUrls = new HashMap<>();

		for (Artifact artifact : artifacts) {

			String fileLocation = artifact.getFileLocation().getFileName();
			String fileName = fileLocation.substring(fileLocation.indexOf('/') + 1, fileLocation.length());
			String signedUrl = getSignedUrl(fileName);
			if (Boolean.TRUE.equals(util.isFileAnImage(artifact.getFileName()))) {
				try {
					signedUrl = setThumnailSignedURL(fileName, new StringBuilder(signedUrl));
				} catch (InvalidKeyException | ErrorResponseException | IllegalArgumentException
						| InsufficientDataException | InternalException | InvalidBucketNameException
						| InvalidExpiresRangeException | InvalidResponseException | NoSuchAlgorithmException
						| XmlParserException | IOException e) {
					log.error("Failed to append thumbnail signed URLs", e);
				}
			}

			mapOfIdAndSASUrls.put(artifact.getFileStoreId(), signedUrl);

		}
		return mapOfIdAndSASUrls;
	}

	private String setThumnailSignedURL(String fileName, StringBuilder url) throws InvalidKeyException,
			ErrorResponseException, IllegalArgumentException, InsufficientDataException, InternalException,
			InvalidBucketNameException, InvalidExpiresRangeException, InvalidResponseException,
			NoSuchAlgorithmException, XmlParserException, IOException {
		String[] imageFormats = { fileStoreConfig.get_large(), fileStoreConfig.get_medium(),
				fileStoreConfig.get_small() };
		for (String format : Arrays.asList(imageFormats)) {
			url.append(",");
			String replaceString = fileName.substring(fileName.lastIndexOf('.'), fileName.length());
			String path = fileName.replaceAll(replaceString, format + replaceString);
			url.append(getSignedUrl(path));
		}
		return url.toString();
	}

	private String getSignedUrl(String fileName) {

		String signedUrl = null;
		try {
			signedUrl = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET)
					.bucket(minioConfig.getBucketName()).object(fileName)
					.expiry(fileStoreConfig.getPreSignedUrlTimeOut()).build());
		} catch (InvalidKeyException | ErrorResponseException | IllegalArgumentException | InsufficientDataException
				| InternalException | InvalidBucketNameException | InvalidExpiresRangeException
				| InvalidResponseException | NoSuchAlgorithmException | XmlParserException | ServerException
				| IOException e) {
			log.error("Failed to generate presigned URL for {}", fileName, e);
		}
		return signedUrl;
	}

	public Resource read(FileLocation fileLocation) {

		Resource resource = null;
		File f = new File(fileLocation.getFileStoreId());

		if (fileLocation.getFileSource() == null || fileLocation.getFileSource().equals(minioConfig.getSource())) {
			String fileName = fileLocation.getFileName().substring(fileLocation.getFileName().indexOf('/') + 1,
					fileLocation.getFileName().length());

			try {
				try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
						.bucket(minioConfig.getBucketName()).object(fileName).build())) {
					java.nio.file.Files.copy(stream, Paths.get(f.getName()),
							java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (InvalidKeyException | ErrorResponseException | IllegalArgumentException
					| InsufficientDataException | InternalException | InvalidBucketNameException
					| InvalidResponseException | NoSuchAlgorithmException | XmlParserException | IOException
					| ServerException e) {
				log.error("Error while downloading the file ", e);
				Map<String, String> map = new HashMap<>();
				map.put("ERROR_MINIO_DOWNLOAD",
						"An error has occured while trying to download image from filestore system .");
				throw new CustomException(map);

			}

			resource = new FileSystemResource(Paths.get(f.getPath()).toFile());

		}
		return resource;
	}

}