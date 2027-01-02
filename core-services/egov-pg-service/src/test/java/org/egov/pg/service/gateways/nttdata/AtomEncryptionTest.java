package org.egov.pg.service.gateways.nttdata;

import org.egov.pg.testsupport.TestApplicationProperties;
import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;

public class AtomEncryptionTest {

    private static final String KEY = TestApplicationProperties.nttAuthEncryptKey();

    @Test
    public void encryptDecryptRoundTripTest() {
        String plain = "test-payload";
        String encrypted = AtomEncryption.encrypt(plain, KEY);
        assertNotNull(encrypted);
        assertEquals(plain, AtomEncryption.decrypt(encrypted, KEY));
    }

    @Test
    public void decryptInvalidHexReturnsNullTest() {
        assertNull(AtomEncryption.decrypt("ZZ", KEY));
    }

    @Test
    public void encryptHandlesLeadingZeroByteTest() {
        String encrypted = AtomEncryption.encrypt(new String(new byte[]{0, 1, 2}, java.nio.charset.StandardCharsets.ISO_8859_1), KEY);
        assertNotNull(encrypted);
    }
}