package org.egov.pg.models;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class CollectionPaymentTest {

    @Test
    public void addPaymentDetailsItemAppendsToExistingListTest() {
        CollectionPayment payment = new CollectionPayment();
        payment.setPaymentDetails(new java.util.ArrayList<>(java.util.List.of(new CollectionPaymentDetail())));
        CollectionPaymentDetail detail = new CollectionPaymentDetail();
        assertEquals(payment, payment.addpaymentDetailsItem(detail));
        assertEquals(2, payment.getPaymentDetails().size());
    }

    @Test
    public void addPaymentDetailsItemInitializesListTest() {
        CollectionPayment payment = new CollectionPayment();
        CollectionPaymentDetail detail = new CollectionPaymentDetail();
        assertEquals(payment, payment.addpaymentDetailsItem(detail));
        assertNotNull(payment.getPaymentDetails());
        assertEquals(1, payment.getPaymentDetails().size());
    }
}