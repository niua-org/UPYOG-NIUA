package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ReceiptReqTest {

    @Test
    public void testBuilderGettersAndSetters() {
        ReceiptReq built = ReceiptReq.builder()
                .receipt(java.util.Collections.emptyList())
                .requestInfo(new org.egov.common.contract.request.RequestInfo())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getReceipt());
        built.setReceipt(java.util.Collections.emptyList());
    }

    @Test
    public void testEqualsAndHashCode() {
        ReceiptReq a = ReceiptReq.builder().build();
        ReceiptReq b = ReceiptReq.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(ReceiptReq.builder().build().toString());
    }

}
