package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionTypeTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(2, TransactionType.values().length);
        assertNotNull(TransactionType.valueOf("Debit"));
        assertNotNull(TransactionType.valueOf("Credit"));
    }

}
