package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class WorkFlowDetailsResponseTest {

    @Test
    public void testGettersAndSetters() {
        WorkFlowDetailsResponse response = new WorkFlowDetailsResponse();
        response.setTenantId("pb");
        response.setAction("FORWARD");
        response.setState("PENDING");
        response.setReceiptHeaderId(1L);
        response.setUser(99L);
        assertEquals("pb", response.getTenantId());
        assertEquals("FORWARD", response.getAction());
        assertEquals(1L, response.getReceiptHeaderId());
    }

}
