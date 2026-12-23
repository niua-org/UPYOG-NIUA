package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import java.math.BigDecimal;

@RunWith(MockitoJUnitRunner.class)
public class TaxAndPaymentTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TaxAndPayment built = TaxAndPayment.builder()
                .billId("test")
                .amountPaid(java.math.BigDecimal.ONE)
                .taxAmount(java.math.BigDecimal.ONE)
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillId());
        built.setBillId("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        TaxAndPayment a = TaxAndPayment.builder().build();
        TaxAndPayment b = TaxAndPayment.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(TaxAndPayment.builder().build().toString());
    }

}
