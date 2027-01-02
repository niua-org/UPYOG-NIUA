package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CollectionPaymentResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        CollectionPaymentResponse built = CollectionPaymentResponse.builder()
                .payments(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getPayments());
        built.setPayments(java.util.Collections.emptyList());
    }

    @Test
    public void testToString() {
        assertNotNull(CollectionPaymentResponse.builder().build().toString());
    }

}
