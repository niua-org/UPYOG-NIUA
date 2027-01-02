package org.egov.access.util;

import org.egov.tracer.model.CustomException;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Utils for the access-control (org.egov.access.util).
 */
public class Utils {

    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("[A-Za-z0-9_.-]+");

    private Utils(){}

    private static final String OPENING_BRACES = "{";
    private static final String CLOSING_BRACES = "}";
    private static final String PARAMETER_PLACEHOLDER_REGEX = "\\{\\w+\\}";
    private static final String ANY_WORD_REGEX = "\\\\w+";


    public static boolean isRegexUri(String url) {
        return url.contains(OPENING_BRACES) && url.contains(CLOSING_BRACES);
    }

    public static boolean isRegexUriMatch(String actionUri, String requestUri){

        return requestUri.matches(getRegexUri(actionUri));
    }

    private static String getRegexUri(String url) {
        return url.replaceAll(PARAMETER_PLACEHOLDER_REGEX, ANY_WORD_REGEX);
    }

    /**
     * Validates role codes before they are embedded in MDMS JsonPath filters.
     */
    public static void validateRoleCodes(List<String> roleCodes) {
        if (roleCodes == null) {
            return;
        }
        for (String code : roleCodes) {
            if (code == null || !ROLE_CODE_PATTERN.matcher(code).matches()) {
                throw new CustomException("INVALID_ROLE_CODE", "Invalid role code: " + code);
            }
        }
    }
}
