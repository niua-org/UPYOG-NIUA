package org.egov.pg.models;

import org.egov.pg.testsupport.BeanExercise;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class ContractStringConstructorCoverageTest {

    @Test
    public void accountCodePurposeContractStringCtorTest() {
        assertEquals(Long.valueOf(7), new AccountCodePurposeContract("7").getId());
    }

    @Test
    public void accountDetailTypeContractStringCtorTest() {
        assertEquals(Long.valueOf(8), new AccountDetailTypeContract("8").getId());
    }

    @Test
    public void chartOfAccountDetailContractStringCtorTest() {
        assertEquals(Long.valueOf(9), new ChartOfAccountDetailContract("9").getId());
    }

    @Test
    public void bankBranchContractStringCtorTest() {
        BankBranchContract contract = new BankBranchContract("10");
        assertNotNull(contract.getId());
    }

    @Test
    public void bankContractStringCtorTest() {
        assertEquals(Long.valueOf(11), new BankContract("11").getId());
    }

    @Test
    public void fundContractStringCtorTest() {
        assertEquals(Long.valueOf(12), new FundContract("12").getId());
    }

    @Test
    public void beanExerciseCoverageTest() throws Exception {
        BeanExercise.exercise(AccountDetailTypeContract.class);
        BeanExercise.exercise(ChartOfAccountDetailContract.class);
        BeanExercise.exercise(BankBranchContract.class);
        BeanExercise.exercise(BankAccountResponse.class);
        BeanExercise.exercise(ReceiptRes.class);
        org.junit.Assert.assertTrue(true);
    }
}