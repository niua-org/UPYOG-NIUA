package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PaymentStatusEnumTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(5, PaymentStatusEnum.values().length);
        assertNotNull(PaymentStatusEnum.valueOf("NEW"));
        assertNotNull(PaymentStatusEnum.valueOf("DEPOSITED"));
        assertNotNull(PaymentStatusEnum.valueOf("CANCELLED"));
        assertNotNull(PaymentStatusEnum.valueOf("DISHONOURED"));
        assertNotNull(PaymentStatusEnum.valueOf("RECONCILED"));
    }

    @Test
    public void testFromValue() {
        assertEquals(PaymentStatusEnum.NEW, PaymentStatusEnum.fromValue("NEW"));
        assertEquals(PaymentStatusEnum.DEPOSITED, PaymentStatusEnum.fromValue("DEPOSITED"));
        assertEquals(PaymentStatusEnum.CANCELLED, PaymentStatusEnum.fromValue("CANCELLED"));
        assertEquals(PaymentStatusEnum.DISHONOURED, PaymentStatusEnum.fromValue("DISHONOURED"));
        assertEquals(PaymentStatusEnum.RECONCILED, PaymentStatusEnum.fromValue("RECONCILED"));
        assertNull(PaymentStatusEnum.fromValue("UNKNOWN_VALUE_XYZ"));
    }

    @Test
    public void testContains() {
        assertTrue(PaymentStatusEnum.contains("NEW"));
        assertFalse(PaymentStatusEnum.contains("not_a_real_constant"));
    }

    @Test
    public void testToString() {
        assertNotNull(PaymentStatusEnum.NEW.toString());
    }

}
