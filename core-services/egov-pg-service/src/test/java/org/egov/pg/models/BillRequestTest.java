package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BillRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BillRequest built = BillRequest.builder()
                .bills(java.util.Collections.emptyList())
                .requestInfo(new org.egov.common.contract.request.RequestInfo())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getBills());
        built.setBills(java.util.Collections.emptyList());
    }

    @Test
    public void testToString() {
        assertNotNull(BillRequest.builder().build().toString());
    }

}
