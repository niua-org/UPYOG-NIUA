package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionSearchResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TransactionSearchResponse built = TransactionSearchResponse.builder()
                .transactions(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        built.setTransactions(java.util.Collections.emptyList());
    }

}
