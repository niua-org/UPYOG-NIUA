package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import java.math.BigDecimal;

@RunWith(MockitoJUnitRunner.class)
public class BillDetailTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BillDetail built = BillDetail.builder()
                .billDescription("test")
                .billId("test")
                .boundary("test")
                .cancellationRemarks("test")
                .channel("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillDescription());
        built.setBillDescription("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        BillDetail a = BillDetail.builder().build();
        BillDetail b = BillDetail.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(BillDetail.builder().build().toString());
    }

    @Test
    public void equalsUsesIdOnlyTest() {
        BillDetail a = BillDetail.builder().id("same").billId("one").build();
        BillDetail b = BillDetail.builder().id("same").billId("two").build();
        assertEquals(a, b);
        assertNotEquals(a, BillDetail.builder().id("other").build());
    }

    @Test
    public void addBillAccountDetailBranchesTest() {
        BillDetail detail = BillDetail.builder().build();
        BillAccountDetail account = BillAccountDetail.builder().id("a1").build();
        assertTrue(detail.addBillAccountDetail(account));
        assertFalse(detail.addBillAccountDetail(account));
        BillAccountDetail second = BillAccountDetail.builder().id("a2").build();
        assertTrue(detail.addBillAccountDetail(second));
    }

}
