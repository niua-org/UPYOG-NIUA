package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BankAccountTest {

    @Test
    public void testNoArgsConstructorAndSetters() {
        BankAccount obj = new BankAccount();
        obj.setAccountNumber("test");
        assertEquals("test", obj.getAccountNumber());
    }

}
