package org.egov.filestore.validator;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOUtils;
import org.apache.tika.Tika;
import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.config.FileStoreConstants;
import org.egov.filestore.domain.model.Artifact;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class StorageValidator {

	private final FileStoreConfig fileStoreConfig;

	@Autowired
	public StorageValidator(FileStoreConfig fileStoreConfig) {
		this.fileStoreConfig = fileStoreConfig;
	}

	public void validate(Artifact artifact) {
		MultipartFile file = artifact.getMultipartFile();
		if (file == null || file.isEmpty()) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, "File must not be empty");
		}
		String originalFilename = file.getOriginalFilename();
		if (originalFilename == null || originalFilename.isBlank()) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, "File must have a filename");
		}
		String extension = (FilenameUtils.getExtension(originalFilename)).toLowerCase();
		validateFileExtention(extension);
		validateFileSize(file, extension);
		validateContentType(artifact.getFileContentInString(), extension);
		validateInputContentType(artifact);
	}

	public void validateMediaFile(Artifact artifact) {
		MultipartFile file = artifact.getMultipartFile();
		validateMediaFilePresent(file);
		String originalFilename = file.getOriginalFilename();
		if (originalFilename == null || originalFilename.isBlank()) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, "Media file must have a filename");
		}
		String extension = FilenameUtils.getExtension(originalFilename).toLowerCase();
		validateMediaExtension(extension);
		validateMediaSize(file);
		validateMediaContentType(file);
		validateMediaDeclaredMime(extension, file.getContentType());
		validateMediaBinaryContent(file, originalFilename);
	}

	private void validateMediaFilePresent(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, "Media file must not be empty");
		}
	}

	private void validateMediaExtension(String extension) {
		if (extension.isBlank() || !fileStoreConfig.getAllowedAudioVideoFormats().contains(extension)) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_MEDIA_TYPE,
					"File extension '" + extension + "' is not in the allowed audio/video formats: "
							+ fileStoreConfig.getAllowedAudioVideoFormats());
		}
	}

	private void validateMediaSize(MultipartFile file) {
		if (file.getSize() > fileStoreConfig.getMediaUploadMaxSizeBytes()) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_MEDIA_TOO_LARGE,
					"Media file exceeds maximum allowed size of " + fileStoreConfig.getMediaUploadMaxSizeBytes()
							+ " bytes");
		}
	}

	private void validateMediaContentType(MultipartFile file) {
		String contentType = file.getContentType();
		if (contentType == null || (!contentType.startsWith("audio/") && !contentType.startsWith("video/"))) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_MEDIA_TYPE,
					"Invalid content type for media upload: " + contentType);
		}
	}

	private void validateMediaDeclaredMime(String extension, String contentType) {
		if (fileStoreConfig.getAllowedFormatsMap().containsKey(extension)) {
			List<String> allowedMimes = fileStoreConfig.getAllowedFormatsMap().get(extension);
			if (!allowedMimes.contains(contentType)) {
				throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_MEDIA_TYPE, "Invalid Content Type");
			}
		}
	}

	private void validateMediaBinaryContent(MultipartFile file, String originalFilename) {
		try (InputStream inputStream = file.getInputStream()) {
			String detectedFormat = new Tika().detect(inputStream, originalFilename);
			if (!detectedFormat.startsWith("audio/") && !detectedFormat.startsWith("video/")) {
				throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_MEDIA_TYPE,
						"File content does not match an audio or video format. Detected: " + detectedFormat);
			}
		} catch (IOException e) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_PARSING_ERROR,
					"Unable to read media file: " + e.getMessage());
		}
	}

	private void validateFileExtention(String extension) {
		if (!fileStoreConfig.getAllowedFormatsMap().containsKey(extension)) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT,
					"Inalvid input provided for file : " + extension
							+ ", please upload any of the allowed formats : " + fileStoreConfig.getAllowedKeySet());
		}
	}

	private void validateContentType(String inputStreamAsString, String extension) {

		String inputFormat = null;
		Tika tika = new Tika();
		try {

			InputStream ipStreamForValidation = IOUtils.toInputStream(inputStreamAsString,
					fileStoreConfig.getImageCharsetType());
			inputFormat = tika.detect(ipStreamForValidation);
			ipStreamForValidation.close();
		} catch (IOException e) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_PARSING_ERROR,
					"not able to parse the input please upload a proper file of allowed type : " + e.getMessage());
		}

		if (!fileStoreConfig.getAllowedFormatsMap().get(extension).contains(inputFormat)) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT,
					"Inalvid input provided for file, the extension does not match the file format. Please upload any of the allowed formats : "
							+ fileStoreConfig.getAllowedKeySet());
		}
	}

	private void validateInputContentType(Artifact artifact) {

		MultipartFile file = artifact.getMultipartFile();
		String contentType = file.getContentType();
		String extension = (FilenameUtils.getExtension(artifact.getMultipartFile().getOriginalFilename())).toLowerCase();

		if (!fileStoreConfig.getAllowedFormatsMap().get(extension).contains(contentType)) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, "Invalid Content Type");
		}
	}

	public void validateFileSize(MultipartFile file, String extension) {
		long fileSize = file.getSize();
		long maxAllowedSize;

		List<String> mediaExts = fileStoreConfig.getAllowedAudioVideoFormats();
		if (mediaExts != null && mediaExts.contains(extension)) {
			maxAllowedSize = fileStoreConfig.getMediaUploadMaxSizeBytes();
		} else if (FileStoreConstants.FORMAT_DXF.equalsIgnoreCase(extension)) {
			maxAllowedSize = fileStoreConfig.getDxfUploadMaxSizeBytes();
		} else {
			maxAllowedSize = fileStoreConfig.getFileUploadMaxSizeBytes();
		}

		if (fileSize > maxAllowedSize) {
			throw new CustomException(FileStoreConstants.EG_FILESTORE_FILE_TOO_LARGE,
					"File (" + file.getOriginalFilename() + ") exceeds maximum allowed size of "
							+ (maxAllowedSize / (1024 * 1024)) + " MB");
		}
	}
}