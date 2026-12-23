package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BankAccountContractTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BankAccountContract built = BankAccountContract.builder()
                .accountNumber("test")
                .accountType("test")
                .description("test")
                .payTo("test")
                .active(true)
                .build();
        assertNotNull(built);
        assertEquals("test", built.getAccountNumber());
        built.setAccountNumber("test");
    }

}
