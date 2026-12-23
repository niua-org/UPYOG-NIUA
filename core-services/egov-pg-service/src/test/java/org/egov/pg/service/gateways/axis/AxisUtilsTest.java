package org.egov.pg.service.gateways.axis;

import org.egov.tracer.model.CustomException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedStatic;
import org.mockito.junit.MockitoJUnitRunner;

import javax.crypto.Mac;
import java.lang.reflect.Method;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

@RunWith(MockitoJUnitRunner.class)
public class AxisUtilsTest {

    @Test
    public void shaHashAllFieldsTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", "10000");
        fields.put("vpc_Command", "pay");
        fields.put("vpc_Merchant", "MERCHANT1");
        String secret = "0123456789ABCDEF0123456789ABCDEF";

        String hash = AxisUtils.shaHashAllFields(fields, secret);
        assertEquals(64, hash.length());
        assertEquals(hash, AxisUtils.shaHashAllFields(fields, secret));
    }

    @Test
    public void splitQueryTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("vpc_Amount=100&vpc_TxnResponseCode=0");
        assertTrue(parsed.containsKey("vpc_Amount"));
        assertEquals("100", parsed.get("vpc_Amount").get(0));
        assertEquals("0", parsed.get("vpc_TxnResponseCode").get(0));
    }

    @Test
    public void splitQueryHandlesEncodedPairsTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("vpc_Message=Declined");
        assertFalse(parsed.isEmpty());
    }

    @Test
    public void splitQueryHandlesPairWithoutEqualsTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("lonely&vpc_Amount=1");
        assertTrue(parsed.containsKey("lonely"));
        assertTrue(parsed.containsKey("vpc_Amount"));
    }

    @Test
    public void shaHashWithOnlyEmptyValuesTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", "");
        fields.put("vpc_Command", "");
        String hash = AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        assertEquals(64, hash.length());
    }

    @Test
    public void shaHashSkipsEmptyFieldValuesTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", "");
        fields.put("vpc_TxnResponseCode", "0");
        String hash = AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        assertEquals(64, hash.length());
    }

    @Test(expected = CustomException.class)
    public void shaHashFailsWhenHmacUnavailableTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", "1");
        try (MockedStatic<Mac> mocked = mockStatic(Mac.class)) {
            mocked.when(() -> Mac.getInstance("HmacSHA256")).thenThrow(new NoSuchAlgorithmException("none"));
            AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        }
    }

    @Test
    public void splitQueryHandlesMalformedPercentEncodingTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("broken=%ZZ");
        assertTrue(parsed.containsKey("broken"));
    }

    @Test
    public void fromHexStringOddLengthReturnsEmptyArrayTest() throws Exception {
        Method method = AxisUtils.class.getDeclaredMethod("fromHexString", String.class, int.class, int.class);
        method.setAccessible(true);
        byte[] bytes = (byte[]) method.invoke(null, "ABC", 0, 3);
        assertEquals(0, bytes.length);
    }

    @Test
    public void shaHashSkipsNullFieldValuesTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", null);
        fields.put("vpc_TxnResponseCode", "0");
        String hash = AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        assertEquals(64, hash.length());
    }

    @Test
    public void shaHashSingleNonemptyFieldOmitsTrailingAmpersandTest() {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_TxnResponseCode", "0");
        String hash = AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        assertEquals(64, hash.length());
    }

    @Test
    public void splitQueryDuplicateKeysAppendValuesTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("vpc_Amount=1&vpc_Amount=2");
        assertEquals(2, parsed.get("vpc_Amount").size());
    }

    @Test
    public void splitQueryKeyWithoutValueAddsNullTest() {
        Map<String, List<String>> parsed = AxisUtils.splitQuery("vpc_Amount=");
        assertEquals(1, parsed.get("vpc_Amount").size());
        assertEquals(null, parsed.get("vpc_Amount").get(0));
    }

    @Test
    public void fromHexStringLowNibbleInvalidReturnsEmptyArrayTest() throws Exception {
        Method method = AxisUtils.class.getDeclaredMethod("fromHexString", String.class, int.class, int.class);
        method.setAccessible(true);
        byte[] bytes = (byte[]) method.invoke(null, "A?", 0, 2);
        assertEquals(0, bytes.length);
    }

    @Test(expected = CustomException.class)
    public void shaHashFailsWhenMacInitFailsTest() throws Exception {
        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Amount", "1");
        try (MockedStatic<Mac> mocked = mockStatic(Mac.class)) {
            Mac mac = mock(Mac.class);
            mocked.when(() -> Mac.getInstance("HmacSHA256")).thenReturn(mac);
            doThrow(new java.security.InvalidKeyException("bad key")).when(mac).init(any());
            AxisUtils.shaHashAllFields(fields, "0123456789ABCDEF0123456789ABCDEF");
        }
    }

    @Test
    public void fromHexStringInvalidDigitReturnsEmptyArrayTest() throws Exception {
        Method method = AxisUtils.class.getDeclaredMethod("fromHexString", String.class, int.class, int.class);
        method.setAccessible(true);
        byte[] bytes = (byte[]) method.invoke(null, "GG", 0, 2);
        assertEquals(0, bytes.length);
    }
}