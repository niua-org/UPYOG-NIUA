package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ReceiptTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Receipt built = Receipt.builder()
                .consumerCode("test")
                .receiptNumber("test")
                .tenantId("test")
                .transactionId("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getConsumerCode());
        built.setConsumerCode("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        Receipt a = Receipt.builder().build();
        Receipt b = Receipt.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(Receipt.builder().build().toString());
    }

}
