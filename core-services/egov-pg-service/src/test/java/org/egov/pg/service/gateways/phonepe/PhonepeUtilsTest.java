package org.egov.pg.service.gateways.phonepe;

import org.junit.Test;

import java.security.NoSuchAlgorithmException;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class PhonepeUtilsTest {

    @Test
    public void buildHashIsDeterministicTest() throws NoSuchAlgorithmException {
        String hash1 = PhonepeUtils.buildHash("payload");
        String hash2 = PhonepeUtils.buildHash("payload");
        assertEquals(hash1, hash2);
        assertNotNull(hash1);
        assertEquals(64, hash1.length());
    }
}