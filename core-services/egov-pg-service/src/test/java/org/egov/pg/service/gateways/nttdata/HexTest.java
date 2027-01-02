package org.egov.pg.service.gateways.nttdata;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class HexTest {

    @Test
    public void encodeAndDecodeHexTest() {
        byte[] original = new byte[]{1, 2, (byte) 255};
        char[] encoded = Hex.encodeHex(original);
        byte[] decoded = Hex.decodeHex(encoded);
        assertEquals(3, decoded.length);
        assertEquals(1, decoded[0]);
    }

    @Test
    public void encodeHexStringTest() {
        assertEquals("6869", Hex.encodeHexString("hi".getBytes()));
    }

    @Test
    public void encodeHexUpperCaseTest() {
        char[] upper = Hex.encodeHex(new byte[]{15}, false);
        assertEquals('F', upper[1]);
    }

    @Test
    public void instanceMethodsTest() throws Exception {
        Hex hex = new Hex();
        assertNotNull(hex.encode("ab".getBytes()));
        assertNotNull(hex.decode("ab".getBytes()));
        assertEquals(Hex.DEFAULT_CHARSET_NAME, hex.getCharsetName());
        assertNotNull(hex.toString());
        Hex custom = new Hex("UTF-8");
        assertEquals("UTF-8", custom.getCharsetName());
    }

    @Test
    public void decodeObjectBranchesTest() {
        Hex hex = new Hex();
        assertNotNull(hex.decode("ab"));
        assertNotNull(hex.decode("ab".toCharArray()));
    }

    @Test
    public void encodeObjectStringAndBytesTest() throws Exception {
        Hex hex = new Hex();
        assertNotNull(hex.encode("hi"));
        assertNotNull(hex.encode("hi".getBytes()));
    }

    @Test
    public void decodeObjectCastExceptionBranchTest() {
        Hex hex = new Hex();
        Object result = hex.decode(Integer.valueOf(1));
        assertEquals(null, result);
    }

    @Test
    public void decodeUnsupportedCharsetReturnsNullTest() {
        Hex hex = new Hex("NO_SUCH_CHARSET_12345");
        assertEquals(null, hex.decode("ab".getBytes()));
    }

    @Test
    public void encodeObjectCastExceptionBranchTest() throws Exception {
        Hex hex = new Hex();
        Object result = hex.encode(Integer.valueOf(1));
        assertEquals(null, result);
    }
}