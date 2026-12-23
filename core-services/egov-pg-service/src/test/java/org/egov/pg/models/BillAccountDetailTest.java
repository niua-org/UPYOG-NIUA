package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import java.math.BigDecimal;

@RunWith(MockitoJUnitRunner.class)
public class BillAccountDetailTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BillAccountDetail built = BillAccountDetail.builder()
                .billDetailId("test")
                .demandDetailId("test")
                .id("test")
                .taxHeadCode("test")
                .tenantId("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillDetailId());
        built.setBillDetailId("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        BillAccountDetail a = BillAccountDetail.builder().build();
        BillAccountDetail b = BillAccountDetail.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(BillAccountDetail.builder().build().toString());
    }

}
