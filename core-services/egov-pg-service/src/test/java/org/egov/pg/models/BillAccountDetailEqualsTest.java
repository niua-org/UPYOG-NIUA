package org.egov.pg.models;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

public class BillAccountDetailEqualsTest {

    @Test
    public void equalsJsonNodeAndNestedPurposeTest() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        BillAccountDetail left = BillAccountDetail.builder()
                .id("1")
                .amount(BigDecimal.ONE)
                .additionalDetails(mapper.createObjectNode().put("a", 1))
                .purpose(Purpose.ARREAR_AMOUNT)
                .build();
        BillAccountDetail right = BillAccountDetail.builder()
                .id("1")
                .amount(BigDecimal.ONE)
                .additionalDetails(mapper.createObjectNode().put("a", 2))
                .purpose(Purpose.CURRENT_AMOUNT)
                .build();
        assertNotEquals(left, right);
        assertFalse(left.equals(null));
    }
}