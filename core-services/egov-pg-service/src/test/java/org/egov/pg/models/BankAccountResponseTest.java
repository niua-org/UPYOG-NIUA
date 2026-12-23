package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BankAccountResponseTest {

    @Test
    public void testNoArgsConstructorAndSetters() {
        BankAccountResponse obj = new BankAccountResponse();
        obj.setBankAccounts(java.util.Collections.emptyList());
        assertNotNull(obj.getBankAccounts());
    }

    @Test
    public void testAllArgsConstructor() {
        BankAccountResponse obj = new BankAccountResponse(new org.egov.common.contract.response.ResponseInfo(),
                java.util.Collections.emptyList());
        assertNotNull(obj.getResponseInfo());
    }

}
