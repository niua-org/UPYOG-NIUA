package org.egov.pg.models;

import org.egov.pg.testsupport.ReflectiveEqualsBranchCoverage;
import org.junit.Assert;
import org.junit.Test;

public class BankBranchContractTest {

    @Test
    public void coversAccessorsAndEquals() throws Exception {
        BankBranchContract obj = new BankBranchContract();
        obj.getId();
        new BankBranchContract("7").getId();
        BankBranchContract.builder().code("c").name("n").address("a")
                .bank(new BankContract("1")).build();
        ReflectiveEqualsBranchCoverage.cover(BankBranchContract.class);

        BankContract sharedBank = new BankContract("1");
        BankBranchContract left = BankBranchContract.builder().code("c").name("n").address("a")
                .bank(sharedBank).active(Boolean.TRUE).build();
        left.setTenantId("tenant-a");

        BankBranchContract same = BankBranchContract.builder().code("c").name("n").address("a")
                .bank(sharedBank).active(Boolean.TRUE).build();
        same.setTenantId("tenant-a");
        Assert.assertEquals(left, same);
        Assert.assertEquals(left.hashCode(), same.hashCode());

        BankBranchContract differentCode = BankBranchContract.builder().code("other").name("n").address("a")
                .bank(sharedBank).active(Boolean.TRUE).build();
        differentCode.setTenantId("tenant-a");
        Assert.assertNotEquals(left, differentCode);

        BankBranchContract differentActive = BankBranchContract.builder().code("c").name("n").address("a")
                .bank(sharedBank).active(Boolean.FALSE).build();
        differentActive.setTenantId("tenant-a");
        Assert.assertNotEquals(left, differentActive);

        Assert.assertNotEquals(left, null);
        Assert.assertNotEquals(left, "other");
    }
}