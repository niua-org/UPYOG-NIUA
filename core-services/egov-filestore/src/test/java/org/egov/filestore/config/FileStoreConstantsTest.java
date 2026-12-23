package org.egov.filestore.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

class FileStoreConstantsTest {

	@Test
	void constantsExposeExpectedCodes() {
		assertEquals("EG_FILESTORE_INVALID_INPUT", FileStoreConstants.EG_FILESTORE_INVALID_INPUT);
		assertEquals("dxf", FileStoreConstants.FORMAT_DXF);
	}

	@Test
	void privateConstructor() throws Exception {
		Constructor<FileStoreConstants> ctor = FileStoreConstants.class.getDeclaredConstructor();
		assertEquals(true, Modifier.isPrivate(ctor.getModifiers()));
		ctor.setAccessible(true);
		ctor.newInstance();
	}
}