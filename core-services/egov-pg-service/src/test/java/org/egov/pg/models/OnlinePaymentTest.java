package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class OnlinePaymentTest {

    @Test
    public void testBuilderGettersAndSetters() {
        OnlinePayment built = OnlinePayment.builder()
                .authorisationStatusCode("test")
                .callBackUrl("test")
                .paymentGatewayName("test")
                .receiptHeader("test")
                .remarks("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getAuthorisationStatusCode());
        built.setAuthorisationStatusCode("test");
    }

}
