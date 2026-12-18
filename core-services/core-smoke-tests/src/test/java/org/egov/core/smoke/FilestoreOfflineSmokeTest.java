package org.egov.core.smoke;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.domain.service.StorageService;
import org.egov.filestore.utils.StorageUtil;
import org.egov.filestore.web.contract.ExternalMediaUploadResponse;
import org.egov.filestore.web.contract.GetFilesByTagResponse;
import org.egov.filestore.web.contract.ResponseFactory;
import org.egov.filestore.web.controller.StorageController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Offline MockMvc smoke for egov-filestore (no live UPYOG gateway or MinIO required).
 */
@Tag("smoke")
class FilestoreOfflineSmokeTest {

	private MockMvc mockMvc;
	private StorageService storageService;
	private ResponseFactory responseFactory;
	private StorageUtil storageUtil;

	@BeforeEach
	void setUp() {
		storageService = mock(StorageService.class);
		responseFactory = mock(ResponseFactory.class);
		storageUtil = mock(StorageUtil.class);
		doReturn(new RequestInfo()).when(storageUtil).getRequestInfo(any());
		mockMvc = MockMvcBuilders
				.standaloneSetup(new StorageController(storageService, responseFactory, storageUtil))
				.setMessageConverters(new MappingJackson2HttpMessageConverter())
				.build();
	}

	@Test
	void tagEndpointReturnsOk() throws Exception {
		doReturn(Collections.emptyList()).when(storageService).retrieveByTag(anyString(), anyString());
		doReturn(new GetFilesByTagResponse(Collections.emptyList())).when(responseFactory)
				.getFilesByTagResponse(any());

		mockMvc.perform(get("/v1/files/tag").param("tenantId", "pb.amritsar").param("tag", "smoke"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.files").isArray());
	}

	@Test
	void externalMediaUploadReturnsCreated() throws Exception {
		doReturn(ExternalMediaUploadResponse.builder().fileStoreId("smoke-id").tenantId("pb.amritsar")
				.contentType("video/mp4").fileSize("4").module("SMOKE").build()).when(storageService)
				.saveMediaFile(any(), anyString(), any(), anyString(), any(RequestInfo.class));

		MockMultipartFile file = new MockMultipartFile("file", "smoke.mp4", "video/mp4", new byte[] { 1, 2, 3, 4 });
		mockMvc.perform(multipart("/v1/files/external-media").file(file).param("tenantId", "pb.amritsar")
				.param("module", "SMOKE"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.fileStoreId").value("smoke-id"))
				.andExpect(jsonPath("$.contentType").value("video/mp4"));
	}

	@Test
	void urlEndpointEmptyIdsReturnsOk() throws Exception {
		mockMvc.perform(get("/v1/files/url").param("tenantId", "pb.amritsar").param("fileStoreIds", ""))
				.andExpect(status().isOk());
	}
}