package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentTypesEnumTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(5, InstrumentTypesEnum.values().length);
        assertNotNull(InstrumentTypesEnum.valueOf("CASH"));
        assertNotNull(InstrumentTypesEnum.valueOf("CHEQUE"));
        assertNotNull(InstrumentTypesEnum.valueOf("DD"));
        assertNotNull(InstrumentTypesEnum.valueOf("ONLINE"));
        assertNotNull(InstrumentTypesEnum.valueOf("CARD"));
    }

    @Test
    public void testContains() {
        assertTrue(InstrumentTypesEnum.contains("CASH"));
        assertFalse(InstrumentTypesEnum.contains("not_a_real_constant"));
    }

}
