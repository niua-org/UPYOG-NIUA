package org.egov.pg.constants;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;

public class TransactionAdditionalFieldsTest {

    @Test
    public void enumValuesTest() {
        assertEquals("BANK_ACCOUNT_NUMBER", TransactionAdditionalFields.BANK_ACCOUNT_NUMBER.name());
        assertEquals(1, TransactionAdditionalFields.values().length);
    }
}