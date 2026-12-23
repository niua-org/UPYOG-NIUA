package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import java.math.BigDecimal;

@RunWith(MockitoJUnitRunner.class)
public class CollectionPaymentDetailTest {

    @Test
    public void testBuilderGettersAndSetters() {
        CollectionPaymentDetail built = CollectionPaymentDetail.builder()
                .billId("test")
                .businessService("test")
                .id("test")
                .manualReceiptNumber("test")
                .receiptNumber("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillId());
        built.setBillId("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        CollectionPaymentDetail a = CollectionPaymentDetail.builder().build();
        CollectionPaymentDetail b = CollectionPaymentDetail.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(CollectionPaymentDetail.builder().build().toString());
    }

}
