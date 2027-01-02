package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionCriteriaTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TransactionCriteria built = TransactionCriteria.builder()
                .billId("test")
                .consumerCode("test")
                .receipt("test")
                .tenantId("test")
                .txnId("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBillId());
        built.setBillId("test");
    }

    @Test
    public void testToString() {
        assertNotNull(TransactionCriteria.builder().build().toString());
    }

}
