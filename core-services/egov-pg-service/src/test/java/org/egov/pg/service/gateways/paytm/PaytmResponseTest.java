package org.egov.pg.service.gateways.paytm;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

@RunWith(MockitoJUnitRunner.class)
public class PaytmResponseTest {

    @Test
    public void testNoArgsConstructor() {
        assertNotNull(new PaytmResponse());
    }

    @Test
    public void testAllArgsConstructorAndGetters() {
        PaytmResponse obj = new PaytmResponse(
                "MID", "TXNID", "ORDERID", "BANKTXNID", "100", "INR", "TXN_SUCCESS",
                "01", "Ok", "date", "GW", "HDFC", "CC", "SALE", "0");
        assertNotNull(obj);
        assertEquals("TXN_SUCCESS", obj.getStatus());
        assertNotNull(obj.toString());
    }
}