package org.egov.filestore.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FileStoreConfigTest {

	@Test
	void suffixGettersAndExplicitSetters() {
		FileStoreConfig config = new FileStoreConfig();
		ReflectionTestUtils.setField(config, "smallSuffix", "-s");
		ReflectionTestUtils.setField(config, "mediumSuffix", "-m");
		ReflectionTestUtils.setField(config, "largeSuffix", "-l");
		assertEquals("-s", config.getSmallSuffix());
		assertEquals("-m", config.getMediumSuffix());
		assertEquals("-l", config.getLargeSuffix());

		config.setMediaUploadMaxSizeBytes(1L);
		config.setDxfUploadMaxSizeBytes(2L);
		config.setFileUploadMaxSizeBytes(3L);
		config.setAllowedAudioVideoFormats(List.of("mp4"));
		assertEquals(1L, config.getMediaUploadMaxSizeBytes());

		Map<String, List<String>> map = new HashMap<>();
		map.put("png", Arrays.asList("image/png"));
		config.setAllowedFormatsMap(map);
		ReflectionTestUtils.invokeMethod(config, "enrichKeysetForFormats");
		assertNotNull(ReflectionTestUtils.getField(config, "allowedKeySet"));
	}

	@Test
	void enrichKeysetForFormats_skipsWhenMapUnset() {
		FileStoreConfig config = new FileStoreConfig();
		config.setAllowedFormatsMap(null);
		ReflectionTestUtils.invokeMethod(config, "enrichKeysetForFormats");
		assertEquals(null, ReflectionTestUtils.getField(config, "allowedKeySet"));
	}
}