package org.egov.filestore.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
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

class StorageValidatorValidateTest {

	private static final byte[] TINY_PNG = Base64.getDecoder().decode(
			"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

	private FileStoreConfig fileStoreConfig;
	private StorageValidator storageValidator;

	@BeforeEach
	void setUp() {
		fileStoreConfig = new FileStoreConfig();
		Map<String, List<String>> formats = new HashMap<>();
		formats.put("png", Arrays.asList("image/png"));
		formats.put("txt", Arrays.asList("text/plain"));
		formats.put("dxf", Arrays.asList("application/dxf", "image/vnd.dxf"));
		fileStoreConfig.setAllowedFormatsMap(formats);
		fileStoreConfig.setAllowedAudioVideoFormats(List.of("mp4"));
		fileStoreConfig.setMediaUploadMaxSizeBytes(10_000_000L);
		fileStoreConfig.setDxfUploadMaxSizeBytes(1000L);
		fileStoreConfig.setFileUploadMaxSizeBytes(5000L);
		ReflectionTestUtils.setField(fileStoreConfig, "imageCharsetType", "UTF-8");
		ReflectionTestUtils.invokeMethod(fileStoreConfig, "enrichKeysetForFormats");
		storageValidator = new StorageValidator(fileStoreConfig);
	}

	@Test
	void validate_happyPathTextFile() {
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
		Artifact artifact = buildArtifact(file, "hello");
		assertDoesNotThrow(() -> storageValidator.validate(artifact));
	}

	@Test
	void validate_pngContentMismatchThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", TINY_PNG);
		Artifact artifact = buildArtifact(file, "not-a-real-png");
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_emptyFileThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", new byte[0]);
		Artifact artifact = buildArtifact(file, "");
		CustomException ex = assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
		assertEquals(FileStoreConstants.EG_FILESTORE_INVALID_INPUT, ex.getCode());
	}

	@Test
	void validate_blankFilenameThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "", "image/png", TINY_PNG);
		Artifact artifact = buildArtifact(file, new String(TINY_PNG));
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_unknownExtensionThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "file.xyz", "application/octet-stream", "x".getBytes());
		Artifact artifact = buildArtifact(file, "x");
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_dxfUsesDxfSizeLimit() {
		byte[] content = "dxf-content".getBytes();
		MockMultipartFile file = new MockMultipartFile("file", "drawing.dxf", "application/dxf", content);
		Artifact artifact = buildArtifact(file, new String(content));
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_mismatchedDeclaredContentTypeThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "img.png", "text/plain", TINY_PNG);
		Artifact artifact = buildArtifact(file, new String(TINY_PNG));
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validateFileSize_standardFileTooLarge() {
		byte[] big = new byte[6000];
		MockMultipartFile file = new MockMultipartFile("file", "img.png", "image/png", big);
		CustomException ex = assertThrows(CustomException.class,
				() -> storageValidator.validateFileSize(file, "png"));
		assertEquals(FileStoreConstants.EG_FILESTORE_FILE_TOO_LARGE, ex.getCode());
	}

	private static Artifact buildArtifact(MockMultipartFile file, String contentString) {
		FileLocation location = new FileLocation("id", "mod", "tag", "tenant", "path", "src");
		return Artifact.builder().multipartFile(file).fileLocation(location).fileContentInString(contentString)
				.build();
	}
}