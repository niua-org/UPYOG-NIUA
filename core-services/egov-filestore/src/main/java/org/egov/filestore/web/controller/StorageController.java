package org.egov.filestore.web.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.egov.common.contract.request.RequestInfo;
import org.egov.filestore.domain.model.FileInfo;
import org.egov.filestore.domain.service.StorageService;
import org.egov.filestore.utils.StorageUtil;
import org.egov.filestore.web.contract.ExternalMediaUploadResponse;
import org.egov.filestore.web.contract.File;
import org.egov.filestore.web.contract.FileStoreResponse;
import org.egov.filestore.web.contract.GetFilesByTagResponse;
import org.egov.filestore.web.contract.ResponseFactory;
import org.egov.filestore.web.contract.StorageResponse;
import org.egov.tracer.model.CustomException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/v1/files")
public class StorageController {

	private final StorageService storageService;
	private final ResponseFactory responseFactory;
	private final StorageUtil storageUtil;
	private static final Logger logger = LoggerFactory.getLogger(StorageController.class);

	@Autowired
	public StorageController(StorageService storageService, ResponseFactory responseFactory,
			StorageUtil storageUtil) {
		this.storageService = storageService;
		this.responseFactory = responseFactory;
		this.storageUtil = storageUtil;
	}

	@GetMapping("/id")
	public ResponseEntity<Resource> getFile(@RequestParam(value = "tenantId") String tenantId,
			@RequestParam("fileStoreId") String fileStoreId) {
		org.egov.filestore.domain.model.Resource fileResource;
		try {
			fileResource = storageService.retrieve(fileStoreId, tenantId);
		} catch (IOException e) {
			logger.error("Error while retrieving file: {}", e.getMessage());
			throw new CustomException("EG_FILESTORE_DOWNLOAD_ERROR", "Failed to retrieve file: " + e.getMessage());
		}
		if (fileResource == null || fileResource.getResource() == null) {
			throw new CustomException("NOT_FOUND", "Invalid filestoreid or tenantid");
		}
		String fileName = fileResource.getFileName()
				.substring(fileResource.getFileName().lastIndexOf('/') + 1, fileResource.getFileName().length());
		String contentType = fileResource.getContentType();
		if (contentType == null || contentType.isBlank()) {
			contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
		}
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
				.header(HttpHeaders.CONTENT_TYPE, contentType)
				.body(fileResource.getResource());
	}

	@GetMapping(value = "/metadata", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<org.egov.filestore.domain.model.Resource> getMetaData(
			@RequestParam(value = "tenantId") String tenantId, @RequestParam("fileStoreId") String fileStoreId) {
		org.egov.filestore.domain.model.Resource fileResource;
		try {
			fileResource = storageService.retrieve(fileStoreId, tenantId);
		} catch (IOException e) {
			logger.error("Error while fetching metadata: {}", e.getMessage());
			throw new CustomException("EG_FILESTORE_DOWNLOAD_ERROR", "Failed to fetch metadata: " + e.getMessage());
		}
		if (fileResource == null) {
			throw new CustomException("NOT_FOUND", "Invalid filestoreid or tenantid");
		}
		fileResource.setResource(null);
		return new ResponseEntity<>(fileResource, HttpStatus.OK);
	}

	@GetMapping(value = "/tag", produces = MediaType.APPLICATION_JSON_VALUE)
	public GetFilesByTagResponse getUrlListByTag(@RequestParam(value = "tenantId") String tenantId,
			@RequestParam("tag") String tag) {
		final List<FileInfo> fileInfoList = storageService.retrieveByTag(tag, tenantId);
		return responseFactory.getFilesByTagResponse(fileInfoList);
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public StorageResponse storeFiles(@RequestParam("file") List<MultipartFile> files,
			@RequestParam(value = "tenantId") String tenantId,
			@RequestParam(value = "module", required = true) String module,
			@RequestParam(value = "tag", required = false) String tag,
			@RequestParam(value = "requestInfo", required = false) String requestInfo) {
		RequestInfo reqInfo = storageUtil.getRequestInfo(requestInfo);
		final List<String> fileStoreIds = storageService.save(files, module, tag, tenantId, reqInfo);
		return getStorageResponse(fileStoreIds, tenantId);
	}

	private StorageResponse getStorageResponse(List<String> fileStorageIds, String tenantId) {
		List<File> files = new ArrayList<>();
		for (String fileStorageId : fileStorageIds) {
			File f = new File(fileStorageId, tenantId);
			files.add(f);
		}
		return new StorageResponse(files);
	}

	@GetMapping("/url")
	public ResponseEntity<Map<String, Object>> getUrls(@RequestParam(value = "tenantId") String tenantId,
			@RequestParam("fileStoreIds") List<String> fileStoreIds) {

		Map<String, Object> responseMap = new HashMap<>();
		if (fileStoreIds.isEmpty()) {
			return new ResponseEntity<>(new HashMap<>(), HttpStatus.OK);
		}
		Map<String, String> maps = storageService.getUrls(tenantId, fileStoreIds);

		List<FileStoreResponse> responses = new ArrayList<>();
		for (Entry<String, String> entry : maps.entrySet()) {
			responses.add(FileStoreResponse.builder().id(entry.getKey()).url(entry.getValue()).build());
		}
		responseMap.putAll(maps);
		responseMap.put("fileStoreIds", responses);

		return new ResponseEntity<>(responseMap, HttpStatus.OK);
	}

	/**
	 * Uploads an audio or video file directly from the client, stores it in the configured
	 * cloud backend (Minio/S3/Azure — same path as regular file uploads), and returns a
	 * {@code fileStoreId}.
	 */
	@PostMapping(value = "/external-media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<ExternalMediaUploadResponse> uploadMedia(@RequestParam("file") MultipartFile file,
			@RequestParam("tenantId") String tenantId, @RequestParam("module") String module,
			@RequestParam(value = "tag", required = false) String tag,
			@RequestParam(value = "requestInfo", required = false) String requestInfo) {

		RequestInfo reqInfo = storageUtil.getRequestInfo(requestInfo);

		logger.info("Media upload request received: tenantId={}, module={}, file={}", tenantId, module,
				file.getOriginalFilename());

		ExternalMediaUploadResponse response = storageService.saveMediaFile(file, module, tag, tenantId, reqInfo);

		return new ResponseEntity<>(response, HttpStatus.CREATED);
	}
}