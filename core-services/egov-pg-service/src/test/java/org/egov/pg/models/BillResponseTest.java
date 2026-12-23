package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BillResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BillResponse built = BillResponse.builder()
                .bill(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getBill());
        built.setBill(java.util.Collections.emptyList());
    }

    @Test
    public void testToString() {
        assertNotNull(BillResponse.builder().build().toString());
    }

}
