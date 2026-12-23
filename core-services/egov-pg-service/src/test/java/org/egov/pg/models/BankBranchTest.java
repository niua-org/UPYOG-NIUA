package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BankBranchTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BankBranch built = BankBranch.builder()
                .address("test")
                .address2("test")
                .city("test")
                .code("test")
                .contactPerson("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getAddress());
        built.setAddress("test");
    }

    @Test
    public void testToString() {
        assertNotNull(BankBranch.builder().build().toString());
    }

}
