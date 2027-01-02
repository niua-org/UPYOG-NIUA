package org.egov.pg.testsupport;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads {@code src/test/resources/application.properties} for unit tests (no production secrets).
 */
public final class TestApplicationProperties {

    private static final Properties PROPS = load();

    private TestApplicationProperties() {
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream in = TestApplicationProperties.class.getClassLoader()
                .getResourceAsStream("application.properties")) {
            if (in == null) {
                throw new IllegalStateException("Missing src/test/resources/application.properties");
            }
            properties.load(in);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        return properties;
    }

    public static String getRequired(String key) {
        String value = PROPS.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing test property: " + key);
        }
        return value;
    }

    public static String nttAuthDecryptKey() {
        return getRequired("nttdata.auth.decrypt.key");
    }

    public static String nttAuthEncryptKey() {
        return getRequired("nttdata.auth.encrypt.key");
    }

    public static String nttMerchantApiCredential() {
        return getRequired("nttdata.merchant.api.credential");
    }

    public static String nttRefundSignatureHashKey() {
        return getRequired("nttdata.refund.signature.hash.key");
    }
}