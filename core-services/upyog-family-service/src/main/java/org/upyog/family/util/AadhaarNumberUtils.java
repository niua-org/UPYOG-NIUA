package org.upyog.family.util;

import org.apache.commons.lang3.StringUtils;

/**
 * Normalization helpers for 12-digit Aadhaar numbers.
 */
public final class AadhaarNumberUtils {

    private AadhaarNumberUtils() {
    }

    /**
     * Extracts exactly twelve digits when the input is a raw 12-digit or separator-formatted Aadhaar value.
     *
     * @param value raw or formatted Aadhaar string
     * @return normalized 12-digit string, or {@code null} if masked or invalid
     */
    public static String normalizeToTwelveDigits(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.matches("^[0-9]{12}$")) {
            return trimmed;
        }
        String upper = trimmed.toUpperCase();
        if (upper.startsWith("XXXXXXXX") && upper.length() == 12) {
            return null;
        }
        String digitsOnly = trimmed.replaceAll("\\D", "");
        if (digitsOnly.length() == 12) {
            return digitsOnly;
        }
        return null;
    }
}
