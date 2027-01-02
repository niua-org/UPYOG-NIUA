package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BusinessAccountDetailsTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BusinessAccountDetails built = BusinessAccountDetails.builder()
                .amount(1.0)
                .businessDetails(1L)
                .chartOfAccounts(1L)
                .id(1L)
                .build();
        assertNotNull(built);
        assertEquals(Double.valueOf(1.0), built.getAmount());
    }

    @Test
    public void testEqualsAndHashCode() {
        BusinessAccountDetails a = BusinessAccountDetails.builder().build();
        BusinessAccountDetails b = BusinessAccountDetails.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

}
