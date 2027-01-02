package org.egov.pg.service.gateways.nttdata;

import org.egov.pg.testsupport.TestApplicationProperties;
import org.junit.Test;
import org.mockito.MockedStatic;

import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import javax.crypto.SecretKeyFactory;

import static junit.framework.TestCase.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mockStatic;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertNull;

public class AuthEncryptionTest {

    private static final String KEY = TestApplicationProperties.nttAuthEncryptKey();

    @Test
    public void roundTripViaStaticHelpersTest() {
        String plain = "{\"atomTokenId\":\"TOKEN1\"}";
        String encrypted = AuthEncryption.getAuthEncrypted(plain, KEY);
        assertNotNull(encrypted);
        assertEquals(plain, AuthEncryption.getAuthDecrypted(encrypted, KEY));
    }

    @Test
    public void getAuthDecryptedInvalidReturnsNullTest() {
        assertNull(AuthEncryption.getAuthDecrypted("not-valid-hex-data", KEY));
    }

    @Test
    public void instanceEncryptDecryptTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        String salt = AuthEncryption.random(16);
        String iv = AuthEncryption.random(16);
        String encrypted = authEncryption.encrypt(salt, iv, "payload");
        assertEquals("payload", authEncryption.decrypt(salt, iv, encrypted));
    }

    @Test
    public void getDecryptedDataReplacesSpacesTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        String salt = AuthEncryption.random(16);
        String iv = AuthEncryption.random(16);
        String encrypted = authEncryption.encrypt(salt, iv, "x");
        String withSpaces = encrypted.replace("+", " ");
        assertEquals("x", authEncryption.getDecryptedData(withSpaces, salt, iv));
    }

    @Test(expected = IllegalStateException.class)
    public void decryptInvalidCiphertextThrowsTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        authEncryption.decrypt(AuthEncryption.random(16), AuthEncryption.random(16), "not-valid-base64!!");
    }

    @Test
    public void getDecryptedDataInvalidReturnsNullTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        assertNull(authEncryption.getDecryptedData("invalid", AuthEncryption.random(16), AuthEncryption.random(16)));
    }

    @Test(expected = IllegalStateException.class)
    public void hexInvalidThrowsTest() {
        AuthEncryption.hex("abc");
    }

    @Test
    public void getAuthEncryptedFailureReturnsNullTest() {
        assertNull(AuthEncryption.getAuthEncrypted("data", ""));
    }

    @Test
    public void base64WithSpacesTest() {
        byte[] raw = new byte[]{1, 2, 3};
        String b64 = AuthEncryption.base64(raw);
        assertNotNull(AuthEncryption.base64(" " + b64 + " "));
    }

    @Test(expected = IllegalStateException.class)
    public void encryptInvalidIvThrowsTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        authEncryption.encrypt(AuthEncryption.random(16), "ab", "payload");
    }

    @Test(expected = IllegalStateException.class)
    public void hexInvalidOddLengthThrowsTest() {
        AuthEncryption.hex("abc");
    }

    @Test
    public void base64RoundTripTest() {
        byte[] raw = new byte[] {1, 2, 3};
        String encoded = AuthEncryption.base64(raw);
        assertEquals(3, AuthEncryption.base64(encoded).length);
    }

    @Test
    public void getAuthEncryptedReturnsNullOnFailureTest() {
        assertNull(AuthEncryption.getAuthEncrypted(null, null));
    }

    @Test(expected = IllegalStateException.class)
    public void decryptTamperedCipherFailsTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        String salt = AuthEncryption.random(16);
        String iv = AuthEncryption.random(16);
        String encrypted = authEncryption.encrypt(salt, iv, "payload");
        authEncryption.decrypt(salt, iv, encrypted.substring(0, Math.max(4, encrypted.length() - 4)));
    }

    @Test
    public void getAuthDecryptedHandlesEncryptionExceptionTest() {
        assertNull(AuthEncryption.getAuthDecrypted("!!!", "bad-key"));
    }

    @Test(expected = IllegalStateException.class)
    public void decryptInvalidSaltFailsTest() throws Exception {
        new AuthEncryption().decrypt("!!", AuthEncryption.random(16), "dGVzdA==");
    }

    @Test
    public void getAuthEncryptedLogsEncryptionFailureTest() {
        try (MockedStatic<AtomEncryption> mocked = mockStatic(AtomEncryption.class)) {
            mocked.when(() -> AtomEncryption.encrypt("plain", KEY))
                    .thenThrow(new RuntimeException("encrypt failed"));
            assertNull(AuthEncryption.getAuthEncrypted("plain", KEY));
        }
    }

    @Test
    public void getAuthDecryptedLogsDecryptionFailureTest() {
        try (MockedStatic<AtomEncryption> mocked = mockStatic(AtomEncryption.class)) {
            mocked.when(() -> AtomEncryption.decrypt("data", KEY))
                    .thenThrow(new RuntimeException("decrypt failed"));
            assertNull(AuthEncryption.getAuthDecrypted("data", KEY));
        }
    }

    @Test
    public void encryptFailureWrapsIllegalStateTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        try {
            authEncryption.encrypt("bad salt!!!", "bad iv!!!", "payload");
            org.junit.Assert.fail("expected IllegalStateException");
        } catch (IllegalStateException expected) {
            assertNotNull(expected.getCause());
        }
    }

    @Test
    public void decryptDoFinalFailureWrapsIllegalStateTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        String salt = AuthEncryption.random(16);
        String iv = AuthEncryption.random(16);
        try {
            authEncryption.decrypt(salt, iv, "totally-invalid-cipher");
            org.junit.Assert.fail("expected IllegalStateException");
        } catch (IllegalStateException expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void encryptInvalidKeySpecThrowsIllegalStateTest() throws Exception {
        AuthEncryption authEncryption = new AuthEncryption();
        try (MockedStatic<SecretKeyFactory> mocked = mockStatic(SecretKeyFactory.class)) {
            SecretKeyFactory factory = mock(SecretKeyFactory.class);
            mocked.when(() -> SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")).thenReturn(factory);
            when(factory.generateSecret(any(KeySpec.class))).thenThrow(new InvalidKeySpecException("bad key"));
            String salt = AuthEncryption.random(16);
            String iv = AuthEncryption.random(16);
            IllegalStateException expected = org.junit.Assert.assertThrows(IllegalStateException.class,
                    () -> authEncryption.encrypt(salt, iv, "payload"));
            assertNotNull(expected.getCause());
        }
    }

    @Test
    public void utilityMethodsTest() {
        byte[] raw = new byte[]{1, 2, 3};
        String b64 = AuthEncryption.base64(raw);
        assertNotNull(AuthEncryption.base64(b64));
        String hex = AuthEncryption.hex(raw);
        assertEquals(3, AuthEncryption.hex(hex).length);
        assertNotNull(AuthEncryption.random(8));
    }
}