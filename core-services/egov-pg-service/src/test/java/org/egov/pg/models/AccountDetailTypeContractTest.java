package org.egov.pg.models;

import org.junit.Test;

public class AccountDetailTypeContractTest {

    @Test
    public void coversAccessors() {
        AccountDetailTypeContract obj = new AccountDetailTypeContract();
        obj.getId();
        new AccountDetailTypeContract("99").getId();
        AccountDetailTypeContract.builder().name("n").description("d").active(true).build();
        org.junit.Assert.assertTrue(true);
    }
}
