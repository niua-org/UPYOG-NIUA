package org.egov.filestore.web.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.domain.service.StorageService;
import org.egov.filestore.utils.StorageUtil;
import org.egov.filestore.web.contract.ResponseFactory;
import org.egov.filestore.web.contract.StorageResponse;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

class StorageControllerCoverageTest {

	private StorageService storageService;
	private ResponseFactory responseFactory;
	private StorageUtil storageUtil;
	private StorageController controller;

	@BeforeEach
	void setUp() {
		storageService = mock(StorageService.class);
		responseFactory = mock(ResponseFactory.class);
		storageUtil = mock(StorageUtil.class);
		controller = new StorageController(storageService, responseFactory, storageUtil);
		when(storageUtil.getRequestInfo(any())).thenReturn(new RequestInfo());
	}

	@Test
	void storeFiles_returnsStorageResponse() {
		MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "data".getBytes());
		when(storageService.save(anyList(), anyString(), any(), anyString(), any())).thenReturn(List.of("fs-1"));

		StorageResponse response = controller.storeFiles(List.of(file), "tenant", "module", "tag", null);
		assertEquals(1, response.getFiles().size());
		assertEquals("fs-1", response.getFiles().get(0).getFileStoreId());
		assertEquals("tenant", response.getFiles().get(0).getTenantId());
	}

	@Test
	void getUrls_emptyIdsReturnsEmptyMap() {
		ResponseEntity<Map<String, Object>> entity = controller.getUrls("tenant", Collections.emptyList());
		assertEquals(HttpStatus.OK, entity.getStatusCode());
		assertNotNull(entity.getBody());
		assertEquals(true, entity.getBody().isEmpty());
	}

	@Test
	void getUrls_nonEmptyBuildsResponse() {
		when(storageService.getUrls("tenant", List.of("a"))).thenReturn(Map.of("a", "http://url"));
		ResponseEntity<Map<String, Object>> entity = controller.getUrls("tenant", List.of("a"));
		assertEquals(HttpStatus.OK, entity.getStatusCode());
		assertNotNull(entity.getBody());
		assertEquals("http://url", entity.getBody().get("a"));
	}

	@Test
	void getFile_ioExceptionWrapsCustomException() throws Exception {
		when(storageService.retrieve(anyString(), anyString())).thenThrow(new IOException("io"));
		assertThrows(CustomException.class, () -> controller.getFile("tenant", "id"));
	}

	@Test
	void getFile_nullResourceThrowsNotFound() throws Exception {
		when(storageService.retrieve(anyString(), anyString())).thenReturn(null);
		assertThrows(CustomException.class, () -> controller.getFile("tenant", "id"));
	}

	@Test
	void getFile_nullInnerResourceThrowsNotFound() throws Exception {
		org.egov.filestore.domain.model.Resource wrapper = new org.egov.filestore.domain.model.Resource("text/plain",
				"bucket/path/file.txt", null, "tenant", "0");
		when(storageService.retrieve(anyString(), anyString())).thenReturn(wrapper);
		assertThrows(CustomException.class, () -> controller.getFile("tenant", "id"));
	}

	@Test
	void getMetaData_ioExceptionWrapsCustomException() throws Exception {
		when(storageService.retrieve(anyString(), anyString())).thenThrow(new IOException("io"));
		assertThrows(CustomException.class, () -> controller.getMetaData("tenant", "id"));
	}

	@Test
	void getMetaData_nullThrowsNotFound() throws Exception {
		when(storageService.retrieve(anyString(), anyString())).thenReturn(null);
		assertThrows(CustomException.class, () -> controller.getMetaData("tenant", "id"));
	}

	@Test
	void getFile_nullContentTypeUsesOctetStream() throws Exception {
		org.egov.filestore.domain.model.Resource resource = new org.egov.filestore.domain.model.Resource(null,
				"path/file.bin", new org.springframework.core.io.ByteArrayResource("x".getBytes()), "tenant", "1");
		when(storageService.retrieve(anyString(), anyString())).thenReturn(resource);
		ResponseEntity<org.springframework.core.io.Resource> entity = controller.getFile("tenant", "id");
		assertEquals(MediaType.APPLICATION_OCTET_STREAM_VALUE,
				entity.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
	}

	@Test
	void getMetaData_stripsResourceFromPayload() throws Exception {
		org.egov.filestore.domain.model.Resource resource = new org.egov.filestore.domain.model.Resource("text/plain",
				"path/file.txt", new ByteArrayResource("x".getBytes()), "tenant", "1 bytes");
		when(storageService.retrieve(anyString(), anyString())).thenReturn(resource);
		ResponseEntity<org.egov.filestore.domain.model.Resource> entity = controller.getMetaData("tenant", "id");
		assertEquals(HttpStatus.OK, entity.getStatusCode());
		assertEquals(null, entity.getBody().getResource());
	}
}