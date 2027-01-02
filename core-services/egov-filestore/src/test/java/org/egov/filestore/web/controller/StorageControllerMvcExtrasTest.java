package org.egov.filestore.web.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.domain.service.StorageService;
import org.egov.filestore.utils.StorageUtil;
import org.egov.filestore.web.contract.ResponseFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = StorageController.class)
class StorageControllerMvcExtrasTest {

	@MockBean
	private StorageService storageService;
	@MockBean
	private ResponseFactory responseFactory;
	@MockBean
	private StorageUtil storageUtil;
	@Autowired
	private StorageController storageController;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		when(storageUtil.getRequestInfo(any())).thenReturn(new RequestInfo());
		when(storageService.save(anyList(), anyString(), any(), anyString(), any())).thenReturn(List.of("fs-100"));
		when(storageService.getUrls(anyString(), anyList())).thenReturn(Map.of("fs-100", "http://signed"));
		mockMvc = MockMvcBuilders.standaloneSetup(storageController)
				.setMessageConverters(new MappingJackson2HttpMessageConverter()).build();
	}

	@Test
	void storeFiles_postReturns201() throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "data".getBytes());
		mockMvc.perform(MockMvcRequestBuilders.multipart("/v1/files").file(file).param("tenantId", "t")
				.param("module", "PGR")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.files[0].fileStoreId").value("fs-100"));
	}

	@Test
	void getUrls_withIdsReturnsPayload() throws Exception {
		mockMvc.perform(MockMvcRequestBuilders.get("/v1/files/url").param("tenantId", "t").param("fileStoreIds", "fs-100")
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.fs-100").value("http://signed"))
				.andExpect(jsonPath("$.fileStoreIds[0].id").value("fs-100"));
	}
}