package org.egov.pg.service.gateways.nttdata;

import org.egov.pg.testsupport.TestApplicationProperties;
import org.junit.Test;

import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;

public class AtomSignatureTest {

    @Test
    public void generateSignatureTest() {
        String signature = AtomSignature.generateSignature(
                TestApplicationProperties.nttRefundSignatureHashKey(), "sign-data");
        assertNotNull(signature);
    }

    @Test
    public void generateSignatureInvalidKeyReturnsNullTest() {
        assertNull(AtomSignature.generateSignature(null, "sign-data"));
    }
}