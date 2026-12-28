package org.egov.user.domain.model;


import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class AddressTest {

    @Test
    public void test_invalid_should_return_false_when_all_fields_are_within_length_limit() {
        final Address address = Address.builder()
                .address(multiplyCharacter(300, "A"))
                .city(multiplyCharacter(300, "B"))
                .pinCode(multiplyCharacter(10, "A"))
                .build();

        assertFalse(address.isInvalid());
    }

    @Test
    public void test_invalid_should_return_true_when_pincode_length_is_greater_than_10() {
        final Address address = Address.builder()
                .address(multiplyCharacter(300, "A"))
                .city(multiplyCharacter(300, "A"))
                .pinCode(multiplyCharacter(11, "A"))
                .build();

        assertTrue(address.isInvalid());
        assertTrue(address.isPinCodeInvalid());
    }

    @Test
    public void test_invalid_should_return_true_when_address_length_is_greater_than_300_characters() {
        final Address address = Address.builder()
                .address(multiplyCharacter(301, "A"))
                .city(multiplyCharacter(300, "E"))
                .pinCode(multiplyCharacter(10, "A"))
                .build();

        assertTrue(address.isInvalid());
        assertTrue(address.isAddressInvalid());
    }

    @Test
    public void test_invalid_should_return_true_when_city_length_is_greater_than_300_characters() {
        final Address address = Address.builder()
                .address(multiplyCharacter(300, "A"))
                .city(multiplyCharacter(301, "D"))
                .pinCode(multiplyCharacter(10, "C"))
                .build();

        assertTrue(address.isInvalid());
        assertTrue(address.isCityInvalid());
    }

    private String multiplyCharacter(int count, String character) {
        return String.join("", Collections.nCopies(count, character));
    }

    @Test
    public void test_validateAdditionalInfo_allowsValidMapWithinLimits() {
        Address address = Address.builder()
                .additionalInfo(Map.of("wing", "A", "meta", Map.of("floor", 2)))
                .build();
        assertDoesNotThrow(() -> address.validateAdditionalInfo());
    }

    @Test
    public void test_validateAdditionalInfo_rejectsNonObject() {
        Address address = Address.builder()
                .additionalInfo(List.of("a", "b"))
                .build();
        CustomException ex = assertThrows(CustomException.class, address::validateAdditionalInfo);
        assertEquals("INVALID_ADDITIONAL_INFO", ex.getCode());
    }

}