package org.egov.filestore.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.filestore.config.FileStoreConfig;
import org.apache.commons.io.IOUtils;

import org.egov.filestore.config.FileStoreConstants;
import org.egov.filestore.domain.model.Artifact;
import org.egov.filestore.domain.model.FileLocation;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

class StorageValidatorRemainingCoverageTest {

	private static final byte[] TINY_PNG = Base64.getDecoder().decode(
			"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

	private StorageValidator storageValidator;
	private FileStoreConfig config;

	@BeforeEach
	void setUp() {
		config = new FileStoreConfig();
		Map<String, List<String>> formats = new HashMap<>();
		formats.put("png", List.of("image/png"));
		formats.put("txt", List.of("text/plain"));
		formats.put("mp4", List.of("video/mp4"));
		formats.put("mp3", List.of("audio/mpeg"));
		config.setAllowedFormatsMap(formats);
		config.setAllowedAudioVideoFormats(List.of("mp4", "mp3", "webm"));
		config.setMediaUploadMaxSizeBytes(500_000L);
		config.setDxfUploadMaxSizeBytes(1000L);
		config.setFileUploadMaxSizeBytes(5000L);
		ReflectionTestUtils.setField(config, "imageCharsetType", StandardCharsets.ISO_8859_1.name());
		ReflectionTestUtils.invokeMethod(config, "enrichKeysetForFormats");
		storageValidator = new StorageValidator(config);
	}

	@Test
	void validate_pngMatchingTikaAndDeclaredType() {
		String pngAsString = new String(TINY_PNG, StandardCharsets.ISO_8859_1);
		MockMultipartFile file = new MockMultipartFile("file", "dot.png", "image/png", TINY_PNG);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString(pngAsString)
				.build();
		assertDoesNotThrow(() -> storageValidator.validate(artifact));
	}

	@Test
	void validate_tikaMismatchThrows() {
		String pngAsString = new String(TINY_PNG, StandardCharsets.ISO_8859_1);
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", TINY_PNG);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString(pngAsString)
				.build();
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_contentTypeParseIOException() {
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString("hello")
				.build();
		try (var mocked = mockStatic(IOUtils.class)) {
			mocked.when(() -> IOUtils.toInputStream(anyString(), anyString())).thenAnswer(invocation -> {
				throw new IOException("parse fail");
			});
			assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
		}
	}

	@Test
	void validate_nullOriginalFilenameThrows() {
		MultipartFile file = mock(MultipartFile.class);
		when(file.isEmpty()).thenReturn(false);
		when(file.getOriginalFilename()).thenReturn(null);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString("x").build();
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validateMedia_nullOriginalFilenameThrows() {
		MultipartFile file = mock(MultipartFile.class);
		when(file.isEmpty()).thenReturn(false);
		when(file.getOriginalFilename()).thenReturn(null);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_nullFilenameThrows() {
		MultipartFile file = mock(MultipartFile.class);
		when(file.isEmpty()).thenReturn(false);
		when(file.getOriginalFilename()).thenReturn("  ");
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_nullContentTypeThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", null, "x".getBytes());
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_extensionNotInFormatsMapSkipsDeclaredMimeCheck() {
		byte[] webm = new byte[] { 0x1a, 0x45, (byte) 0xdf, (byte) 0xa3, 0, 0, 0, 8, 'w', 'e', 'b', 'm', 0, 0, 0, 8,
				'w', 'e', 'b', 'm' };
		MockMultipartFile file = new MockMultipartFile("file", "clip.webm", "video/webm", webm);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertDoesNotThrow(() -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_declaredMimeMismatchThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/avi", "content".getBytes());
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		CustomException ex = assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
		assertEquals(FileStoreConstants.EG_FILESTORE_INVALID_MEDIA_TYPE, ex.getCode());
	}

	@Test
	void validateMedia_binaryNotAudioOrVideoThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", "plain-text".getBytes());
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_ioOnReadThrowsParsingError() throws Exception {
		MultipartFile file = mock(MultipartFile.class);
		when(file.isEmpty()).thenReturn(false);
		when(file.getOriginalFilename()).thenReturn("clip.mp4");
		when(file.getContentType()).thenReturn("video/mp4");
		when(file.getSize()).thenReturn(10L);
		when(file.getInputStream()).thenThrow(new IOException("stream broken"));
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateMedia_nullFileThrows() {
		Artifact artifact = Artifact.builder().multipartFile(null)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertThrows(CustomException.class, () -> storageValidator.validateMediaFile(artifact));
	}

	@Test
	void validateFileSize_whenMediaListUnsetUsesStandardCap() {
		config.setAllowedAudioVideoFormats(null);
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[600_000]);
		assertThrows(CustomException.class, () -> storageValidator.validateFileSize(file, "mp4"));
	}

	@Test
	void validateFileSize_mediaExtensionUsesMediaCap() {
		byte[] chunk = new byte[600_000];
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", chunk);
		assertThrows(CustomException.class, () -> storageValidator.validateFileSize(file, "mp4"));
	}

	@Test
	void validate_emptyMultipartThrows() {
		MockMultipartFile empty = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
		Artifact artifact = Artifact.builder().multipartFile(empty)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString("").build();
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validate_inputContentTypeMismatchThrows() {
		MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "application/json", "hello".getBytes());
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).fileContentInString("hello")
				.build();
		assertThrows(CustomException.class, () -> storageValidator.validate(artifact));
	}

	@Test
	void validateMedia_validMp4MatchingMimeAndTika() {
		byte[] mp4Header = new byte[] { 0, 0, 0, 24, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0, 0, 0, 0, 'm', 'p', '4',
				'1', 'm', 'p', '4', '2', 'i', 's', 'o', 'm' };
		MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", mp4Header);
		Artifact artifact = Artifact.builder().multipartFile(file)
				.fileLocation(new FileLocation("id", "m", "t", "tenant", "p", "s")).build();
		assertDoesNotThrow(() -> storageValidator.validateMediaFile(artifact));
	}
}