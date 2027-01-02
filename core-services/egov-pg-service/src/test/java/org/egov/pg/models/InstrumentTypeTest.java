package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentTypeTest {

    @Test
    public void testBuilderGettersAndSetters() {
        InstrumentType built = InstrumentType.builder()
                .description("test")
                .id("test")
                .active(true)
                .instrumentTypeProperties(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getDescription());
        built.setDescription("test");
    }

}
