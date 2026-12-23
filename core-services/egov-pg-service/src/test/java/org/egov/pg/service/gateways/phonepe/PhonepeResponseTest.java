package org.egov.pg.service.gateways.phonepe;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class PhonepeResponseTest {

    @Test
    public void constructorsAndGettersTest() {
        assertNotNull(new PhonepeResponse());
        PhonepeResponse response = new PhonepeResponse(true, "PAYMENT_SUCCESS", "ok", "TXN1", "MERCH",
                "100", "REF", "STATE", "00");
        assertEquals(Boolean.TRUE, response.getSuccess());
        assertNotNull(response.toString());
    }
}