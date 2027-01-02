package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionDumpTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TransactionDump built = TransactionDump.builder()
                .txnId("test")
                .txnRequest("test")
                .txnResponse(new Object())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getTxnId());
        built.setTxnId("test");
    }

}
