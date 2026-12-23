package org.egov.pg.models;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FundContractTest {

    @Test
    public void stringIdConstructorTest() {
        FundContract contract = new FundContract("42");
        assertEquals(Long.valueOf(42), contract.getId());
    }
}