package digit.models.coremodels.user.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum AddressType {
    // This order should not be interrupted
    PERMANENT("PERMANENT"), CORRESPONDENCE("CORRESPONDENCE"), USUALADDRESS("CORRESPONDENCE"), EVENTADDRESS("CORRESPONDENCE"), PRESENTADDRESS("CORRESPONDENCE"), PROPERTYADDRESS("CORRESPONDENCE"), OTHER("OTHER");

    @JsonCreator
    public static AddressType fromValue(String text) {
        if (text == null) {
            return null;
        }
        for (AddressType b : AddressType.values()) {
            if (b.name().equalsIgnoreCase(text)) {
                return b;
            }
        }
        for (AddressType b : AddressType.values()) {
            if (String.valueOf(b.value).equals(text)) {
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
