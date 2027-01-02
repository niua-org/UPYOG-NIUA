package org.egov.pg.service.gateways.nttdata;

import org.junit.Test;

import java.security.NoSuchAlgorithmException;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class NttdataUtilsTest {

    @Test
    public void buildHashTest() throws NoSuchAlgorithmException {
        String hash = NttdataUtils.buildHash("payload");
        assertNotNull(hash);
        assertEquals(64, hash.length());
    }
}