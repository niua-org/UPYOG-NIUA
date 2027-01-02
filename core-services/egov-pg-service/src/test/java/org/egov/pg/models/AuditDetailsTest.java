package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class AuditDetailsTest {

    @Test
    public void testBuilderGettersAndSetters() {
        AuditDetails built = AuditDetails.builder()
                .createdBy("test")
                .lastModifiedBy("test")
                .createdTime(1L)
                .lastModifiedTime(1L)
                .build();
        assertNotNull(built);
        assertEquals("test", built.getCreatedBy());
        built.setCreatedBy("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        AuditDetails a = AuditDetails.builder().build();
        AuditDetails b = AuditDetails.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(AuditDetails.builder().build().toString());
    }

}
