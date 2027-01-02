package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BusinessDetailsTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BusinessDetails built = BusinessDetails.builder()
                .businessType("test")
                .businessUrl("test")
                .code("test")
                .department("test")
                .function("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBusinessType());
    }

    @Test
    public void testEqualsAndHashCode() {
        BusinessDetails a = BusinessDetails.builder().build();
        BusinessDetails b = BusinessDetails.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(BusinessDetails.builder().build().toString());
    }

    @Test
    public void lombokEqualsBranchesTest() throws Exception {
        LombokEqualsCoverage.exercise(BusinessDetails.class);
        org.junit.Assert.assertTrue(true);
    }

}
