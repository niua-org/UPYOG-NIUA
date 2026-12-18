package org.egov.filestore.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.config.FileStoreConstants;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class StorageValidatorBranchCoverageTest {

	private StorageValidator storageValidator;

	@BeforeEach
	void setUp() {
		FileStoreConfig config = new FileStoreConfig();
		Map<String, List<String>> formats = new HashMap<>();
		formats.put("mp4", List.of("video/mp4"));
		formats.put("txt", List.of("text/plain"));
		config.setAllowedFormatsMap(formats);
		config.setAllowedAudioVideoFormats(List.of("mp4"));
		config.setMediaUploadMaxSizeBytes(100L);
		config.setDxfUploadMaxSizeBytes(1000L);
		config.setFileUploadMaxSizeBytes(50L);
		ReflectionTestUtils.setField(config, "imageCharsetType", "UTF-8");
		ReflectionTestUtils.invokeMethod(config, "enrichKeysetForFormats");
		storageValidator = new StorageValidator(config);
	}

	@Test
	void validateMediaExtension_blankExtensionThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "media.", "video/mp4", new byte[] { 1 });
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("", "m", "t", "tenant", "x", null)).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMediaDeclaredMime_notInMap_skipsMimeCheck() {
		MockMultipartFile file = new MockMultipartFile("file", "clip.webm", "video/webm", new byte[] { 1, 2, 3 });
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("", "m", "t", "tenant", "x", null)).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateFileSize_mediaExtensionUsesMediaLimit() {
		byte[] large = new byte[120];
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", large);
		CustomException ex = assertThrows(CustomException.class,
				() -> storageValidator.validateFileSize(file, "mp4"));
		assertEquals(FileStoreConstants.EG_FILESTORE_FILE_TOO_LARGE, ex.getCode());
	}

	@Test
	void validate_nullMultipartThrows() {
		Artifact artifact = Artifact.builder().multipartFile(null)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "f", null)).fileContentInString("x").build();
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}
}