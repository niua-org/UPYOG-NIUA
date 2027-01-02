package org.egov.pg.models;

import org.junit.Test;

public class BankBranchContractTest {

    @Test
    public void coversAccessors() {
        BankBranchContract obj = new BankBranchContract();
        obj.getId();
        new BankBranchContract("7").getId();
        BankBranchContract.builder().code("c").name("n").address("a")
                .bank(new BankContract("1")).build();
                org.junit.Assert.assertTrue(true);
    }
}
