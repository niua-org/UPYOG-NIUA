package org.egov.pg.service.gateways.paygov;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Checksum;

import org.egov.tracer.model.CustomException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
class PayGovUtils {

    private PayGovUtils() {
    }

    static Map<String, List<String>> splitQuery(String params) {
        final Map<String, List<String>> queryPairs = new LinkedHashMap<>();
        try {
            final String[] pairs = params.split("&");
            for (String pair : pairs) {
                final int idx = pair.indexOf("=");
                final String key = idx > 0 ? URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name()) : pair;
                if (!queryPairs.containsKey(key)) {
                    queryPairs.put(key, new LinkedList<>());
                }
                final String value = idx > 0 && pair.length() > idx + 1
                        ? URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                        : null;
                queryPairs.get(key).add(value);
            }

        } catch (UnsupportedEncodingException e) {
            log.error("Failed to decode query parameters", e);
        }
        return queryPairs;
    }

    public static void validateTransaction(String txMsg, String secretKey) {
        int splitIndex = txMsg.lastIndexOf("|");
        String txChecksumvalue = txMsg.substring(splitIndex + 1);
        String generatedChecksum = generateCRC32Checksum(txMsg.substring(0, splitIndex), secretKey);
        if (!generatedChecksum.equals(txChecksumvalue)) {
            throw new CustomException("CHECKSUM_VALIDATION_FAILED", "Fraud transaction, Checksum did not match");
        }
    }

    public static String generateCRC32Checksum(String message, String secretKey) {
        String msg = message + "|" + secretKey;
        log.debug("Computing PayGov CRC32 checksum for message length={}", message.length());
        byte[] bytes = msg.getBytes(StandardCharsets.UTF_8);
        Checksum checksum = new CRC32();
        checksum.update(bytes, 0, bytes.length);
        long checksumValue = checksum.getValue();
        log.debug("CRC32 checksum for input string is: {}", checksumValue);
        return String.valueOf(checksumValue);
    }
}