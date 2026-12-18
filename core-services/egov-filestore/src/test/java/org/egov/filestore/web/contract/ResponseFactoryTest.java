package org.egov.filestore.web.contract;

import org.egov.filestore.domain.model.FileInfo;
import org.egov.filestore.domain.model.FileLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;

class ResponseFactoryTest {

	private ResponseFactory responseFactory;

	private static final String module = "pgr";
	private static final String tag = "tag";
	private static final String fileStoreId1 = "FileStoreID1";
	private static final String fileStoreId2 = "FileStoreID2";
	private static final String contentType1 = "contentType1";
	private static final String contentType2 = "contentType2";
	private static final String tenantId = "default";
	private static final String filename = "fileName";
	private static final String fileSource = "diskFileStorage";

	@BeforeEach
	void setUp() {
		responseFactory = new ResponseFactory("/fileStore");
	}

	@Test
	void testGetFilesByTagResponseFromFileInfo() {
		FileLocation fileLocation1 = new FileLocation(fileStoreId1, module, tag, tenantId, filename, fileSource);
		FileLocation fileLocation2 = new FileLocation(fileStoreId2, module, tag, tenantId, filename, fileSource);
		FileInfo fileInfo1 = new FileInfo(contentType1, fileLocation1, tenantId);
		FileInfo fileInfo2 = new FileInfo(contentType2, fileLocation2, tenantId);
		List<FileInfo> listOfFileInfo = asList(fileInfo1, fileInfo2);

		GetFilesByTagResponse result = responseFactory.getFilesByTagResponse(listOfFileInfo);

		assertThat(result.getFiles().get(0).getContentType()).isEqualTo(contentType1);
		assertThat(result.getFiles().get(0).getUrl()).isEqualTo
				("/fileStore/v1/files/id?fileStoreId=FileStoreID1&tenantId=default");
		assertThat(result.getFiles().get(1).getContentType()).isEqualTo(contentType2);
		assertThat(result.getFiles().get(1).getUrl()).isEqualTo
				("/fileStore/v1/files/id?fileStoreId=FileStoreID2&tenantId=default");
	}
}