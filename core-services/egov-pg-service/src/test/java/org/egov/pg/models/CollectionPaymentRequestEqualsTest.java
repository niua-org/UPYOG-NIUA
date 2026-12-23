package org.egov.pg.models;

import org.egov.common.contract.request.RequestInfo;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

public class CollectionPaymentRequestEqualsTest {

    @Test
    public void dataEqualsNestedFieldsTest() {
        CollectionPaymentRequest left = CollectionPaymentRequest.builder()
                .requestInfo(new RequestInfo())
                .payment(CollectionPayment.builder().id("p1").build())
                .build();
        CollectionPaymentRequest right = CollectionPaymentRequest.builder()
                .requestInfo(new RequestInfo())
                .payment(CollectionPayment.builder().id("p2").build())
                .build();
        assertNotEquals(left, right);
        assertFalse(left.equals(null));
        assertFalse(left.equals(new Object()));
    }
}