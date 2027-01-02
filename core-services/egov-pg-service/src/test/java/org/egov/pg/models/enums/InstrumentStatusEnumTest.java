package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentStatusEnumTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(7, InstrumentStatusEnum.values().length);
        assertNotNull(InstrumentStatusEnum.valueOf("APPROVED"));
        assertNotNull(InstrumentStatusEnum.valueOf("APPROVAL_PENDING"));
        assertNotNull(InstrumentStatusEnum.valueOf("TO_BE_SUBMITTED"));
        assertNotNull(InstrumentStatusEnum.valueOf("REMITTED"));
        assertNotNull(InstrumentStatusEnum.valueOf("REJECTED"));
        assertNotNull(InstrumentStatusEnum.valueOf("CANCELLED"));
        assertNotNull(InstrumentStatusEnum.valueOf("DISHONOURED"));
    }

    @Test
    public void testFromValue() {
        assertNull(InstrumentStatusEnum.fromValue("UNKNOWN_VALUE_XYZ"));
        for (InstrumentStatusEnum value : InstrumentStatusEnum.values()) {
            assertEquals(value, InstrumentStatusEnum.fromValue(value.toString()));
        }
    }

    @Test
    public void testCategoryAndStatusesByCategory() {
        assertTrue(InstrumentStatusEnum.APPROVED.isCategory(InstrumentStatusEnum.Category.OPEN));
        assertTrue(InstrumentStatusEnum.REJECTED.isCategory(InstrumentStatusEnum.Category.CLOSED));
        assertFalse(InstrumentStatusEnum.statusesByCategory(InstrumentStatusEnum.Category.OPEN).isEmpty());
        assertFalse(InstrumentStatusEnum.statusesByCategory(InstrumentStatusEnum.Category.CLOSED).isEmpty());
        assertFalse(InstrumentStatusEnum.APPROVED.isCategory(InstrumentStatusEnum.Category.CLOSED));
        assertTrue(InstrumentStatusEnum.REJECTED.isCategory(InstrumentStatusEnum.Category.CLOSED));
    }

    @Test
    public void testToString() {
        assertNotNull(InstrumentStatusEnum.APPROVED.toString());
    }

}