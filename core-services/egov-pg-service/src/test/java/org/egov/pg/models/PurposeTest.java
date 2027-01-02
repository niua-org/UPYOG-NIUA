package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PurposeTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(8, Purpose.values().length);
        assertNotNull(Purpose.valueOf("ARREAR_AMOUNT"));
        assertNotNull(Purpose.valueOf("CURRENT_AMOUNT"));
        assertNotNull(Purpose.valueOf("ADVANCE_AMOUNT"));
        assertNotNull(Purpose.valueOf("ARREAR_LATEPAYMENT_CHARGES"));
        assertNotNull(Purpose.valueOf("CURRENT_LATEPAYMENT_CHARGES"));
        assertNotNull(Purpose.valueOf("CHEQUE_BOUNCE_PENALTY"));
        assertNotNull(Purpose.valueOf("REBATE"));
        assertNotNull(Purpose.valueOf("OTHERS"));
    }

    @Test
    public void testFromValue() {
        assertEquals(Purpose.ARREAR_AMOUNT, Purpose.fromValue("ARREAR_AMOUNT"));
        assertEquals(Purpose.CURRENT_AMOUNT, Purpose.fromValue("CURRENT_AMOUNT"));
        assertEquals(Purpose.ADVANCE_AMOUNT, Purpose.fromValue("ADVANCE_AMOUNT"));
        assertEquals(Purpose.ARREAR_LATEPAYMENT_CHARGES, Purpose.fromValue("ARREAR_LATEPAYMENT_CHARGES"));
        assertEquals(Purpose.CURRENT_LATEPAYMENT_CHARGES, Purpose.fromValue("CURRENT_LATEPAYMENT_CHARGES"));
        assertEquals(Purpose.CHEQUE_BOUNCE_PENALTY, Purpose.fromValue("CHEQUE_BOUNCE_PENALTY"));
        assertEquals(Purpose.REBATE, Purpose.fromValue("REBATE"));
        assertEquals(Purpose.OTHERS, Purpose.fromValue("OTHERS"));
        assertNull(Purpose.fromValue("UNKNOWN_VALUE_XYZ"));
    }

    @Test
    public void testToString() {
        assertNotNull(Purpose.ARREAR_AMOUNT.toString());
    }

}
