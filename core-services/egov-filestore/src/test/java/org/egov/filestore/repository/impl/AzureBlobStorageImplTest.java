package org.egov.filestore.repository.impl;

import org.egov.filestore.config.FileStoreConfig;
import org.egov.filestore.repository.AzureClientFacade;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.UnsupportedEncodingException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class AzureBlobStorageImplTest {

	private AzureBlobStorageImpl azureBlobStorageImpl;

	@BeforeEach
	void setUp() {
		azureBlobStorageImpl = new AzureBlobStorageImpl(mock(AzureClientFacade.class), mock(CloudFileMgrUtils.class),
				mock(FileStoreConfig.class));
	}

	@Test
	void testUpload() throws UnsupportedEncodingException {
		ByteArrayInputStream inputStream = new ByteArrayInputStream("AAAAAAAA".getBytes("UTF-8"));
		BufferedImage image = new BufferedImage(1, 1, 1);
		Executable uploadWithoutClient = () -> azureBlobStorageImpl.upload(null, "Complete Path", inputStream, 3L,
				image, "Extension");
		assertThrows(CustomException.class, uploadWithoutClient);
	}

	@Test
	void testUploadDefaultArguments() {
		BufferedImage image = new BufferedImage(1, 1, 1);
		Executable uploadDefaults = () -> azureBlobStorageImpl.upload(null, "Complete Path", null, 3L, image,
				"Extension");
		assertThrows(CustomException.class, uploadDefaults);
	}

	@Test
	void testUploadNullImage() {
		assertThrows(CustomException.class,
				() -> azureBlobStorageImpl.upload(null, "Complete Path", null, 3L, null, "Extension"));
	}
}