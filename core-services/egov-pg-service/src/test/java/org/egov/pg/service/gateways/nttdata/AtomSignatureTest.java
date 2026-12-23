package org.egov.pg.service.gateways.nttdata;

import org.junit.Test;

import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;

public class AtomSignatureTest {

    @Test
    public void generateSignatureTest() {
        String signature = AtomSignature.generateSignature("KEY123657234", "sign-data");
        assertNotNull(signature);
    }

    @Test
    public void generateSignatureInvalidKeyReturnsNullTest() {
        assertNull(AtomSignature.generateSignature(null, "sign-data"));
    }
}