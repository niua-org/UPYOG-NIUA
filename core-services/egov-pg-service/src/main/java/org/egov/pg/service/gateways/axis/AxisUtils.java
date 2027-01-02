package org.egov.pg.service.gateways.axis;

import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.CustomException;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Slf4j
class AxisUtils {

    private static final char[] hexTable = new char[]{
            '0', '1', '2', '3', '4', '5', '6', '7',
            '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'};

    private static final Charset ISO_8859_1 = StandardCharsets.ISO_8859_1;

    private AxisUtils() {
    }

    private static byte[] fromHexString(String s, int offset, int length) {
        if ((length % 2) != 0) {
            return new byte[0];
        }
        byte[] byteArray = new byte[length / 2];
        int j = 0;
        int end = offset + length;
        for (int i = offset; i < end; i += 2) {
            int highNibble = Character.digit(s.charAt(i), 16);
            int lowNibble = Character.digit(s.charAt(i + 1), 16);
            if (highNibble == -1 || lowNibble == -1) {
                return new byte[0];
            }
            byteArray[j++] = (byte) (((highNibble << 4) & 0xf0) | (lowNibble & 0x0f));
        }
        return byteArray;
    }

  /**
   * Returns Hex output of byte array
   */
    private static String hex(byte[] input) {
        StringBuilder sb = new StringBuilder(input.length * 2);

        for (byte anInput : input) {
            sb.append(hexTable[(anInput >> 4) & 0xf]);
            sb.append(hexTable[anInput & 0xf]);
        }
        return sb.toString();
    }


    static String shaHashAllFields(Map<String, String> fields, String secret) {

        List<String> fieldNames = new ArrayList<>(fields.keySet());
        Collections.sort(fieldNames);

        StringBuilder buf = new StringBuilder();

        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = fields.get(fieldName);
            if ((fieldValue != null) && !fieldValue.isEmpty()) {
                buf.append(fieldName).append("=").append(fieldValue);
                if (itr.hasNext()) {
                    buf.append('&');
                }
            }
        }
        byte[] mac;
        try {
            byte[] b = fromHexString(secret, 0, secret.length());
            SecretKey key = new SecretKeySpec(b, "HmacSHA256");
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(key);

            m.update(buf.toString().getBytes(ISO_8859_1));
            mac = m.doFinal();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Error occurred while generating hash for fields "+fields.toString(), e);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Hash generation failed, gateway redirect URI " +
                    "cannot be generated");
        }
        return hex(mac);

    }

    static Map<String, List<String>> splitQuery(String params) {
        final Map<String, List<String>> queryPairs = new LinkedHashMap<>();
        try {
            final String[] pairs = params.split("&");
            for (String pair : pairs) {
                final int idx = pair.indexOf("=");
                final String key = idx > 0 ? URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8) : pair;
                if (!queryPairs.containsKey(key)) {
                    queryPairs.put(key, new LinkedList<>());
                }
                final String value = idx > 0 && pair.length() > idx + 1 ? URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8) : null;
                queryPairs.get(key).add(value);
            }

        } catch (IllegalArgumentException e) {
            log.error("Exception while splitting query: " + e.getMessage());
        }
        return queryPairs;
    }
}