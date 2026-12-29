package digit.models.coremodels.user.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Allowed keys for non-PII {@code additionalInfo} metadata on {@code AddressV2}.
 */
public enum AdditionalInfoKey {
    ZONE("zone"),
    DOOR_NO("doorNo");

    private final String value;

    AdditionalInfoKey(String value) {
        this.value = value;
    }

    /**
     * Returns the string key used in {@code additionalInfo} JSON objects.
     *
     * @return the JSON key string
     */
    @JsonValue
    public String getValue() {
        return value;
    }

    /**
     * Resolves an {@link AdditionalInfoKey} from its string key (case-sensitive).
     *
     * @param value key string
     * @return matching {@link AdditionalInfoKey}, or {@code null} if not found
     */
    @JsonCreator
    public static AdditionalInfoKey fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (AdditionalInfoKey key : AdditionalInfoKey.values()) {
            if (key.value.equals(value)) {
                return key;
            }
        }
        return null;
    }
}
