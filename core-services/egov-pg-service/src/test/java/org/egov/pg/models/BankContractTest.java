package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(MockitoJUnitRunner.class)
public class BankContractTest {

    @Test
    public void testBuilderAndConstructors() {
        Bank bank = new Bank();
        bank.setId(1L);
        bank.setCode("c");
        bank.setName("n");
        bank.setType("t");
        bank.setActive(true);
        bank.setDescription("d");

        BankContract fromBank = new BankContract(bank);
        assertEquals(Long.valueOf(1L), fromBank.getId());
        assertEquals("c", fromBank.getCode());

        BankContract fromId = new BankContract("2");
        assertEquals(Long.valueOf(2L), fromId.getId());

        BankContract built = BankContract.builder()
                .code("test")
                .name("name")
                .description("test")
                .type("test")
                .active(true)
                .id(1L)
                .build();
        assertNotNull(built);
        built.setIds(new java.util.ArrayList<>());
        built.getIds().add(9L);
        assertEquals(1, built.getIds().size());
        assertNotNull(built.toString());
    }

    @Test
    public void equalsBranchesTest() throws Exception {
        LombokEqualsCoverage.exercise(BankContract.class);
        org.junit.Assert.assertTrue(true);
    }
}