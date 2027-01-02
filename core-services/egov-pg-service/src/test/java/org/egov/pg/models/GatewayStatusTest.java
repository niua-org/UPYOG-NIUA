package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import org.egov.pg.service.Gateway;
import static org.mockito.Mockito.mock;

@RunWith(MockitoJUnitRunner.class)
public class GatewayStatusTest {

    @Test
    public void testAllArgsConstructorAndToString() {
        Gateway gateway = mock(Gateway.class);
        GatewayStatus status = new GatewayStatus(gateway, true);
        assertTrue(status.isActive());
        assertEquals(gateway, status.getGateway());
        assertNotNull(status.toString());
    }

}
