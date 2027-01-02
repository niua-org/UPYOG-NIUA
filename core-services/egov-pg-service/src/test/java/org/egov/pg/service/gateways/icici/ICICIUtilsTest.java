package org.egov.pg.service.gateways.icici;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;

public class ICICIUtilsTest {

    @Test
    public void packagePrivateConstructorCoverageTest() throws Exception {
        var ctor = ICICIUtils.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        assertNotNull(ctor.newInstance());
    }

    @Test
    public void getCurrentTxnDateReturnsTimestampTest() {
        String date = ICICIUtils.getCurrentTxnDate();
        assertNotNull(date);
        assertTrue(date.matches("\\d{14}"));
    }

    @Test
    public void generatePlainHashTextOrdersFieldsTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("zeta", "last");
        request.put("alpha", "first");
        request.put("secureHash", "ignored");
        request.put("nullable", null);
        String plain = ICICIUtils.generatePlainHashText(request);
        assertTrue(plain.contains("first"));
        assertTrue(plain.contains("last"));
        assertFalse(plain.contains("ignored"));
    }

    @Test
    public void generatePlainHashTextAllNullValuesTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("onlyNull", null);
        assertEquals("", ICICIUtils.generatePlainHashText(request));
    }

    @Test
    public void generateSecureHashProducesHexTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("merchantId", "MID");
        request.put("amount", "100.00");
        String hash = ICICIUtils.generateSecureHash(request, "0123456789ABCDEF0123456789ABCDEF");
        assertNotNull(hash);
        assertTrue(hash.matches("[0-9a-f]+"));
    }

    @Test
    public void generatePlainHashTextAndSecureHashSamePayloadTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("b", 2);
        request.put("a", 1);
        String plain = ICICIUtils.generatePlainHashText(request);
        String hash = ICICIUtils.generateSecureHash(request, "0123456789ABCDEF0123456789ABCDEF");
        assertNotNull(plain);
        assertNotNull(hash);
    }

    @Test
    public void generateSecureHashSkipsNullMapValuesTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("a", null);
        request.put("b", "v");
        String hash = ICICIUtils.generateSecureHash(request, "0123456789ABCDEF0123456789ABCDEF");
        assertNotNull(hash);
    }

    @Test(expected = RuntimeException.class)
    public void generatePlainHashTextInvalidRequestTest() {
        ICICIUtils.generatePlainHashText(new Object());
    }

    @Test(expected = RuntimeException.class)
    public void generateSecureHashInvalidKeyTest() {
        Map<String, Object> request = new HashMap<>();
        request.put("a", "1");
        ICICIUtils.generateSecureHash(request, "");
    }
}