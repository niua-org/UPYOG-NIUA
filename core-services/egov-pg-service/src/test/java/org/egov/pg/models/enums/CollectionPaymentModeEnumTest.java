package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CollectionPaymentModeEnumTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(5, CollectionPaymentModeEnum.values().length);
        assertNotNull(CollectionPaymentModeEnum.valueOf("CASH"));
        assertNotNull(CollectionPaymentModeEnum.valueOf("CHEQUE"));
        assertNotNull(CollectionPaymentModeEnum.valueOf("DD"));
        assertNotNull(CollectionPaymentModeEnum.valueOf("ONLINE"));
        assertNotNull(CollectionPaymentModeEnum.valueOf("CARD"));
    }

    @Test
    public void testFromValue() {
        assertEquals(CollectionPaymentModeEnum.CASH, CollectionPaymentModeEnum.fromValue("CASH"));
        assertEquals(CollectionPaymentModeEnum.CHEQUE, CollectionPaymentModeEnum.fromValue("CHEQUE"));
        assertEquals(CollectionPaymentModeEnum.DD, CollectionPaymentModeEnum.fromValue("DD"));
        assertEquals(CollectionPaymentModeEnum.ONLINE, CollectionPaymentModeEnum.fromValue("ONLINE"));
        assertEquals(CollectionPaymentModeEnum.CARD, CollectionPaymentModeEnum.fromValue("CARD"));
        assertNull(CollectionPaymentModeEnum.fromValue("UNKNOWN_VALUE_XYZ"));
    }

    @Test
    public void testContains() {
        assertTrue(CollectionPaymentModeEnum.contains("CASH"));
        assertFalse(CollectionPaymentModeEnum.contains("not_a_real_constant"));
    }

    @Test
    public void testToString() {
        assertNotNull(CollectionPaymentModeEnum.CASH.toString());
    }

}
