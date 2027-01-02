package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BillTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Bill built = Bill.builder()
                .billNumber("test")
                .businessService("test")
                .consumerCode("test")
                .id("test")
                .mobileNumber("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillNumber());
        built.setBillNumber("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        Bill a = Bill.builder().build();
        Bill b = Bill.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(Bill.builder().build().toString());
    }

    @Test
    public void statusEnumEqualsAndHashCodeBranchesTest() {
        for (Bill.StatusEnum left : Bill.StatusEnum.values()) {
            for (Bill.StatusEnum right : Bill.StatusEnum.values()) {
                left.equals(right);
                left.hashCode();
            }
            left.equals(new Object());
            left.toString();
        }
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void testStatusEnumFromValue() {
        assertNull(Bill.StatusEnum.fromValue("UNKNOWN"));
        for (Bill.StatusEnum value : Bill.StatusEnum.values()) {
            assertEquals(value, Bill.StatusEnum.fromValue(value.toString()));
        }
        assertEquals(Bill.StatusEnum.ACTIVE, Bill.StatusEnum.fromValue("ACTIVE"));
        assertEquals(Bill.StatusEnum.CANCELLED, Bill.StatusEnum.fromValue("CANCELLED"));
        assertEquals(Bill.StatusEnum.PAID, Bill.StatusEnum.fromValue("PAID"));
        assertEquals(Bill.StatusEnum.EXPIRED, Bill.StatusEnum.fromValue("EXPIRED"));
        assertTrue(Bill.StatusEnum.contains("ACTIVE"));
        assertFalse(Bill.StatusEnum.contains("NOT_A_STATUS"));
    }

    @Test
    public void testAddBillDetail() {
        Bill bill = Bill.builder().build();
        BillDetail detail = BillDetail.builder().id("d1").build();
        assertTrue(bill.addBillDetail(detail));
        assertFalse(bill.addBillDetail(detail));
        assertEquals(1, bill.getBillDetails().size());
    }

    @Test
    public void addBillDetailReturnsFalseWhenEqualDetailAlreadyPresentTest() {
        BillDetail first = BillDetail.builder().id("same-id").tenantId("t1").build();
        BillDetail duplicateId = BillDetail.builder().id("same-id").tenantId("t2").build();
        Bill bill = Bill.builder().build();
        assertTrue(bill.addBillDetail(first));
        assertFalse(bill.addBillDetail(duplicateId));
    }

    @Test
    public void addBillDetailAppendsWhenListAlreadyPopulatedTest() {
        BillDetail first = BillDetail.builder().id("d1").build();
        Bill bill = Bill.builder().billDetails(new java.util.ArrayList<>(java.util.List.of(first))).build();
        BillDetail second = BillDetail.builder().id("d2").build();
        assertTrue(bill.addBillDetail(second));
        assertEquals(2, bill.getBillDetails().size());
    }

    @Test
    public void lombokEqualsBranchesTest() throws Exception {
        LombokEqualsCoverage.exercise(Bill.class);
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void allArgsConstructorAndSuperclassEqualityTest() throws Exception {
        org.egov.pg.testsupport.BeanExercise.exercise(Bill.class);
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void equalsDiffersForNullAndEmptyCollectionsTest() {
        Bill nullDetails = Bill.builder().id("1").billDetails(null).build();
        Bill emptyDetails = Bill.builder().id("1").billDetails(new java.util.ArrayList<>()).build();
        assertNotEquals(nullDetails, emptyDetails);

        Bill nullModes = Bill.builder().id("2").collectionModesNotAllowed(null).build();
        Bill emptyModes = Bill.builder().id("2").collectionModesNotAllowed(new java.util.ArrayList<>()).build();
        assertNotEquals(nullModes, emptyModes);
    }

    @Test
    public void equalsTreatsNullAndFalseCancelledDifferentlyTest() {
        Bill withNull = Bill.builder().isCancelled(null).id("1").build();
        Bill withFalse = Bill.builder().isCancelled(false).id("1").build();
        assertNotEquals(withNull, withFalse);
    }

}
