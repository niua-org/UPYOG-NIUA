package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PgDetailTest {

    @Test
    public void testBuilderGettersAndSetters() {
        PgDetail built = PgDetail.builder()
                .createdBy("test")
                .lastModifiedBy("test")
                .merchantId("test")
                .merchantPassword("test")
                .merchantSecretKey("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getCreatedBy());
        built.setCreatedBy("test");
    }

    @Test
    public void testToString() {
        assertNotNull(PgDetail.builder().build().toString());
    }

}
