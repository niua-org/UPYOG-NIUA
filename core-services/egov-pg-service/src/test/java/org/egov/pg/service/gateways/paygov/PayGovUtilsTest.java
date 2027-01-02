package org.egov.pg.service.gateways.paygov;

import org.egov.tracer.model.CustomException;
import org.junit.Test;
import org.mockito.MockedStatic;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertTrue;

public class PayGovUtilsTest {

    @Test
    public void generateAndValidateChecksumTest() {
        String message = "0100|MERCHANT|SERVICE|ORDER1";
        String secret = "secretKey";
        String checksum = PayGovUtils.generateCRC32Checksum(message, secret);
        String payload = message + "|" + checksum;
        PayGovUtils.validateTransaction(payload, secret);
    }

    @Test(expected = CustomException.class)
    public void validateTransactionFailsForTamperedChecksumTest() {
        PayGovUtils.validateTransaction("0100|MERCHANT|12345", "secretKey");
    }

    @Test
    public void splitQueryTest() {
        Map<String, List<String>> query = PayGovUtils.splitQuery("orderId=1&status=ok");
        assertFalse(query.isEmpty());
        assertEquals("1", query.get("orderId").get(0));
    }

    @Test
    public void splitQueryHandlesBareKeyTest() {
        Map<String, List<String>> query = PayGovUtils.splitQuery("flag&orderId=1");
        assertTrue(query.containsKey("flag"));
    }

    @Test(expected = CustomException.class)
    public void validateTransactionEmptyChecksumTest() {
        PayGovUtils.validateTransaction("0100|MERCHANT|", "secretKey");
    }

    @Test
    public void splitQueryDuplicateKeyAppendsSecondValueTest() {
        Map<String, List<String>> query = PayGovUtils.splitQuery("orderId=1&orderId=2");
        assertEquals(2, query.get("orderId").size());
    }

    @Test
    public void splitQueryKeyWithoutValueTest() {
        Map<String, List<String>> query = PayGovUtils.splitQuery("orderId=");
        assertEquals(1, query.get("orderId").size());
        assertEquals(null, query.get("orderId").get(0));
    }

    @Test
    public void splitQueryUnsupportedEncodingHandledTest() {
        try (MockedStatic<URLDecoder> mocked = mockStatic(URLDecoder.class)) {
            mocked.when(() -> URLDecoder.decode(anyString(), anyString()))
                    .thenThrow(new UnsupportedEncodingException("bad charset"));
            Map<String, List<String>> query = PayGovUtils.splitQuery("orderId=1");
            assertTrue(query.isEmpty());
        }
    }
}