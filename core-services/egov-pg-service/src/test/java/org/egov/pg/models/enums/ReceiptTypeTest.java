package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ReceiptTypeTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(3, ReceiptType.values().length);
        assertNotNull(ReceiptType.valueOf("ADHOC"));
        assertNotNull(ReceiptType.valueOf("BILLBASED"));
        assertNotNull(ReceiptType.valueOf("CHALLAN"));
    }

    @Test
    public void testGetNameAndToString() {
        assertNotNull(ReceiptType.ADHOC.getName());
        assertNotNull(ReceiptType.ADHOC.toString());
    }

}
