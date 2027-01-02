package org.egov.filestore.web.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Collections;

import org.junit.jupiter.api.Test;

class WebContractDtoTest {

	@Test
	void externalMediaUploadResponse_noArgConstructor() {
		ExternalMediaUploadResponse empty = new ExternalMediaUploadResponse();
		empty.setFileStoreId("fs");
		assertEquals("fs", empty.getFileStoreId());
	}

	@Test
	void externalMediaUploadResponse_gettersSettersAndBuilder() {
		ExternalMediaUploadResponse built = ExternalMediaUploadResponse.builder().fileStoreId("fs").tenantId("t")
				.contentType("video/mp4").fileSize("10").module("m").tag("tag").build();
		assertEquals("fs", built.getFileStoreId());
		assertEquals("t", built.getTenantId());
		assertEquals("video/mp4", built.getContentType());

		ExternalMediaUploadResponse viaCtor = new ExternalMediaUploadResponse("fs2", "t2", "audio/mp3", "20", "mod",
				"tg");
		viaCtor.setFileStoreId("fs3");
		viaCtor.setTenantId("t3");
		viaCtor.setContentType("audio/mp3");
		viaCtor.setFileSize("30");
		viaCtor.setModule("mod2");
		viaCtor.setTag("tg2");
		assertEquals("fs3", viaCtor.getFileStoreId());
		assertEquals("tg2", viaCtor.getTag());
	}

	@Test
	void fileAndStorageResponse() {
		File file = new File("id", "tenant");
		assertEquals("id", file.getFileStoreId());
		assertEquals("tenant", file.getTenantId());
		StorageResponse storageResponse = new StorageResponse(Collections.singletonList(file));
		assertEquals(1, storageResponse.getFiles().size());
	}

	@Test
	void fileStoreResponseAndTagResponse() {
		FileStoreResponse fs = FileStoreResponse.builder().id("i").url("u").build();
		assertEquals("u", fs.getUrl());
		GetFilesByTagResponse tagResponse = new GetFilesByTagResponse(
				Collections.singletonList(new FileRecord("url", "text/plain")));
		assertEquals("text/plain", tagResponse.getFiles().get(0).getContentType());
		assertNotNull(tagResponse.getFiles().get(0).getUrl());
	}
}