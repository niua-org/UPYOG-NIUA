package org.upyog.family.util;

import org.apache.commons.lang3.StringUtils;

/**
 * Normalization and UIDAI Verhoeff validation helpers for 12-digit Aadhaar numbers.
 */
public final class AadhaarNumberUtils {

    private static final String UIDAI_AADHAAR_REGEX = "^[2-9][0-9]{11}$";

    private static final int[][] VERHOEFF_D = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 2, 3, 4, 0, 6, 7, 8, 9, 5},
            {2, 3, 4, 0, 1, 7, 8, 9, 5, 6},
            {3, 4, 0, 1, 2, 8, 9, 5, 6, 7},
            {4, 0, 1, 2, 3, 9, 5, 6, 7, 8},
            {5, 9, 8, 7, 6, 0, 4, 3, 2, 1},
            {6, 5, 9, 8, 7, 1, 0, 4, 3, 2},
            {7, 6, 5, 9, 8, 2, 1, 0, 4, 3},
            {8, 7, 6, 5, 9, 3, 2, 1, 0, 4},
            {9, 8, 7, 6, 5, 4, 3, 2, 1, 0}
    };

    private static final int[][] VERHOEFF_P = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 5, 7, 6, 2, 8, 3, 0, 9, 4},
            {5, 8, 0, 3, 7, 9, 6, 1, 4, 2},
            {8, 9, 1, 6, 0, 4, 3, 5, 2, 7},
            {9, 4, 5, 3, 1, 2, 6, 8, 7, 0},
            {4, 2, 8, 6, 5, 7, 3, 9, 0, 1},
            {2, 7, 9, 3, 8, 0, 6, 4, 1, 5},
            {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}
    };

    private AadhaarNumberUtils() {
    }

    /**
     * Extracts and validates twelve UIDAI Aadhaar digits (non-masked, matching {@code ^[2-9][0-9]{11}$}
     * and passing the Verhoeff checksum) from a raw or separator-formatted value.
     *
     * @param value raw or formatted Aadhaar string
     * @return normalized 12-digit UIDAI Aadhaar string, or {@code null} if masked or invalid
     */
    public static String normalizeToTwelveDigits(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.toUpperCase().startsWith("XXXXXXXX") && trimmed.length() == 12) {
            return null;
        }
        String digitsOnly = trimmed.matches("^[0-9]{12}$") ? trimmed : trimmed.replaceAll("[\\s-]", "");
        if (!digitsOnly.matches(UIDAI_AADHAAR_REGEX) || !isValidVerhoeff(digitsOnly)) {
            return null;
        }
        return digitsOnly;
    }

    /**
     * Returns true if {@code value} represents a valid 12-digit UIDAI Aadhaar number with Verhoeff checksum.
     *
     * @param value candidate Aadhaar string
     * @return true when valid
     */
    public static boolean isValidUidaiAadhaar(String value) {
        return normalizeToTwelveDigits(value) != null;
    }

    /**
     * Verifies the Verhoeff check digit for a numeric digit string.
     *
     * @param digits numeric digit string
     * @return true when Verhoeff checksum evaluates to 0
     */
    public static boolean isValidVerhoeff(String digits) {
        if (StringUtils.isBlank(digits)) {
            return false;
        }
        int c = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            if (digit < 0 || digit > 9) {
                return false;
            }
            c = VERHOEFF_D[c][VERHOEFF_P[i % 8][digit]];
        }
        return c == 0;
    }
}
