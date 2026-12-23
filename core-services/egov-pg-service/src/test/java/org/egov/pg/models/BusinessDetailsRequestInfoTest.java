package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BusinessDetailsRequestInfoTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BusinessDetailsRequestInfo built = BusinessDetailsRequestInfo.builder()
                .businessType("test")
                .businessUrl("test")
                .code("test")
                .department("test")
                .function("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBusinessType());
        built.setBusinessType("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        BusinessDetailsRequestInfo a = BusinessDetailsRequestInfo.builder().build();
        BusinessDetailsRequestInfo b = BusinessDetailsRequestInfo.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(BusinessDetailsRequestInfo.builder().build().toString());
    }

}
