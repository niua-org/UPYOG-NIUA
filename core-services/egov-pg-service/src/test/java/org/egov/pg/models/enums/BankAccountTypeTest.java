package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BankAccountTypeTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(3, BankAccountType.values().length);
        assertNotNull(BankAccountType.valueOf("RECEIPTS"));
        assertNotNull(BankAccountType.valueOf("PAYMENTS"));
        assertNotNull(BankAccountType.valueOf("RECEIPTS_PAYMENTS"));
    }

}
