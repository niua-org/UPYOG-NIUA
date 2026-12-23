package org.egov.pg.constants;

import org.junit.Test;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertTrue;

public class PgConstantsTest {

    @Test
    public void constantsHaveExpectedValuesTest() {
        assertEquals("Transaction initiated", PgConstants.TXN_INITIATED);
        assertEquals("Transaction successful", PgConstants.TXN_SUCCESS);
        assertEquals("Transaction failed at gateway", PgConstants.TXN_FAILURE_GATEWAY);
        assertEquals("en_IN", PgConstants.NOTIFICATION_LOCALE);
        assertEquals("PG_NOTIFICATION", PgConstants.PG_NOTIFICATION);
        assertEquals("egov-pg", PgConstants.PG_MODULE);
        assertTrue(PgConstants.PG_TXN_IN_LABEL.startsWith("eg_pg"));
    }
}