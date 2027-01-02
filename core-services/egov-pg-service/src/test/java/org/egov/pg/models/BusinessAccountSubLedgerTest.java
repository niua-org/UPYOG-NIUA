package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BusinessAccountSubLedgerTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BusinessAccountSubLedger built = BusinessAccountSubLedger.builder()
                .amount(1.0)
                .businessAccountDetails(1L)
                .detailKey(1L)
                .detailType(1L)
                .id(1L)
                .build();
        assertNotNull(built);
        assertEquals(Double.valueOf(1.0), built.getAmount());
    }

    @Test
    public void testEqualsAndHashCode() {
        BusinessAccountSubLedger a = BusinessAccountSubLedger.builder().build();
        BusinessAccountSubLedger b = BusinessAccountSubLedger.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

}
