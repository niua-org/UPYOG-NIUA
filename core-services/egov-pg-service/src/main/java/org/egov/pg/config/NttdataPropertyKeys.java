package org.egov.pg.config;

/**
 * Spring {@code application.properties} keys for the NTTDATA/Atom gateway.
 */
public final class NttdataPropertyKeys {

    public static final String MERCHANT_API_CREDENTIAL = "nttdata.merchant.api.credential";

    public static final String REFUND_SIGNATURE_HASH_KEY = "nttdata.refund.signature.hash.key";

    public static final String AUTH_DECRYPT_KEY = "nttdata.auth.decrypt.key";

    public static final String AUTH_ENCRYPT_KEY = "nttdata.auth.encrypt.key";

    private NttdataPropertyKeys() {
    }
}