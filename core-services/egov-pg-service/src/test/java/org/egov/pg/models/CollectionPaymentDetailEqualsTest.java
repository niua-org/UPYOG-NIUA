package org.egov.pg.models;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

public class CollectionPaymentDetailEqualsTest {

    @Test
    public void equalsJsonNodeBranchTest() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        CollectionPaymentDetail left = CollectionPaymentDetail.builder()
                .totalDue(BigDecimal.TEN)
                .totalAmountPaid(BigDecimal.ONE)
                .additionalDetails(mapper.createObjectNode().put("x", 1))
                .build();
        CollectionPaymentDetail right = CollectionPaymentDetail.builder()
                .totalDue(BigDecimal.TEN)
                .totalAmountPaid(BigDecimal.ONE)
                .additionalDetails(null)
                .build();
        assertNotEquals(left, right);
        assertFalse(left.equals(null));
    }
}