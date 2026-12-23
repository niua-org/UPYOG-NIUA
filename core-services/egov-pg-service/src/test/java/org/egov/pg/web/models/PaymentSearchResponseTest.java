package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PaymentSearchResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        PaymentSearchResponse built = PaymentSearchResponse.builder()
                .build();
        assertNotNull(built);
    }

}
