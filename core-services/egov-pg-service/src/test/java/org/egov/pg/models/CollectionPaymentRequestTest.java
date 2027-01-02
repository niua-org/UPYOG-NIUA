package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CollectionPaymentRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        CollectionPaymentRequest built = CollectionPaymentRequest.builder()
                .requestInfo(new org.egov.common.contract.request.RequestInfo())
                .build();
        assertNotNull(built);
        built.setRequestInfo(new org.egov.common.contract.request.RequestInfo());
    }

    @Test
    public void testToString() {
        assertNotNull(CollectionPaymentRequest.builder().build().toString());
    }

}
