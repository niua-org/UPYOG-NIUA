package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentStatusTest {

    @Test
    public void testBuilderGettersAndSetters() {
        InstrumentStatus built = InstrumentStatus.builder()
                .description("test")
                .id("test")
                .moduleType("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getDescription());
        built.setDescription("test");
    }

    @Test
    public void testToString() {
        assertNotNull(InstrumentStatus.builder().build().toString());
    }

}
