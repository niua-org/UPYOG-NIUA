package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TransactionResponse built = TransactionResponse.builder()
                .transactions(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        built.setTransactions(java.util.Collections.emptyList());
    }

}
