package org.egov.garbageservice.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Address category accepted by the user service.
 */
public enum AddressType {
    PERMANENT("PERMANENT"), CORRESPONDENCE("CORRESPONDENCE"), OTHER("OTHER");

    /**
     * Returns the address type for a text value, or null when the text does not match.
     *
     * @param text address type text
     * @return matching type, or null
     */
    @JsonCreator
    public static AddressType fromValue(String text) {
        for (AddressType b : AddressType.values()) {
            if (String.valueOf(b.value).equalsIgnoreCase(text)) {
                return b;
            }
        }
        return null;
    }

    private String value;

    AddressType(String value) {
        this.value = value;
    }
}
