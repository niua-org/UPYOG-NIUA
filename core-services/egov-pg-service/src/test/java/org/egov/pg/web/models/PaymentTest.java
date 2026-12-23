package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PaymentTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Payment built = Payment.builder()
                .gateway("test")
                .module("test")
                .orderId("test")
                .productInfo("test")
                .tenantId("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getGateway());
        built.setGateway("test");
    }

}
