package org.egov.pg.service.gateways.paygov;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class PayGovGatewayStatusResponseTest {

    @Test
    public void noArgsConstructorTest() {
        assertNotNull(new PayGovGatewayStatusResponse());
    }

    @Test
    public void statusConstructorAndAccessorsTest() {
        PayGovGatewayStatusResponse response = new PayGovGatewayStatusResponse("0100");
        assertEquals("0100", response.getTxFlag());
        response.setOrderId("ORDER1");
        response.setServiceId("svc");
        response.setCustomerId("cust");
        response.setTransactionAmount("100");
        response.setCurrencyCode("INR");
        response.setPaymentMode("UPI");
        response.setResponseDateTime("now");
        response.setSurePayTxnId("SP1");
        response.setBankTransactionNo("BNK1");
        response.setTransactionStatus("ok");
        response.setAdditionalInfo1("a1");
        response.setAdditionalInfo2("a2");
        response.setAdditionalInfo3("a3");
        response.setAdditionalInfo4("a4");
        response.setAdditionalInfo5("a5");
        response.setErrorCode("0");
        response.setErrorMessage("ok");
        response.setErrorDescription("desc");
        response.setCheckSum("chk");
        response.setMessageType("0100");
        response.setSurePayMerchantId("M1");
        assertNotNull(response.toString());
        assertEquals("ORDER1", response.getOrderId());
        assertEquals("a1", response.getAdditionalInfo1());
    }
}