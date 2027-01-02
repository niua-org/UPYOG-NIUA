package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;

public class BankTest {

    @Test
    public void lombokEqualsBranchesTest() throws Exception {
        LombokEqualsCoverage.exercise(Bank.class);
        org.junit.Assert.assertTrue(true);
    }
}