package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionCreateResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TransactionCreateResponse built = TransactionCreateResponse.builder()
                .transaction(org.egov.pg.models.Transaction.builder().tenantId("pb").txnAmount("1").billId("b").consumerCode("c").taxAndPayments(java.util.Collections.emptyList()).productInfo("p").gateway("gw").callbackUrl("http://x").user(org.egov.pg.web.models.User.builder().name("n").mobileNumber("9").tenantId("t").build()).build())
                .build();
        assertNotNull(built);
        built.setTransaction(org.egov.pg.models.Transaction.builder().tenantId("pb").txnAmount("1").billId("b").consumerCode("c").taxAndPayments(java.util.Collections.emptyList()).productInfo("p").gateway("gw").callbackUrl("http://x").user(org.egov.pg.web.models.User.builder().name("n").mobileNumber("9").tenantId("t").build()).build());
    }

}
