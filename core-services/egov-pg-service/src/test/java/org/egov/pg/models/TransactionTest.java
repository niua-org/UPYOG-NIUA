package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TransactionTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Transaction built = Transaction.builder()
                .bankTransactionNo("test")
                .billId("test")
                .callbackUrl("test")
                .consumerCode("test")
                .gateway("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBankTransactionNo());
        built.setBankTransactionNo("test");
    }

    @Test
    public void testToString() {
        assertNotNull(Transaction.builder().build().toString());
    }

    @Test
    public void testTxnStatusEnumFromValue() {
        assertNull(Transaction.TxnStatusEnum.fromValue("UNKNOWN"));
        assertEquals(Transaction.TxnStatusEnum.SUCCESS, Transaction.TxnStatusEnum.fromValue("SUCCESS"));
        assertEquals(Transaction.TxnStatusEnum.FAILURE, Transaction.TxnStatusEnum.fromValue("FAILURE"));
        assertEquals(Transaction.TxnStatusEnum.PENDING, Transaction.TxnStatusEnum.fromValue("PENDING"));
    }

}
