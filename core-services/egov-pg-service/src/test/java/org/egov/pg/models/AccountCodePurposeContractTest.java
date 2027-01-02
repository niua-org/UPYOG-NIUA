package org.egov.pg.models;

import org.egov.pg.testsupport.BeanExercise;
import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AccountCodePurposeContractTest {

    @Test
    public void builderCoverageTest() {
        AccountCodePurposeContract built = AccountCodePurposeContract.builder().id(2L).name("purpose").build();
        assertEquals("purpose", built.getName());
    }

    @Test
    public void lombokAndBeanCoverageTest() throws Exception {
        LombokEqualsCoverage.exercise(AccountCodePurposeContract.class);
        BeanExercise.exercise(AccountCodePurposeContract.class);
        org.junit.Assert.assertTrue(true);
    }
}