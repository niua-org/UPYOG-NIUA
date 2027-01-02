package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class SurrenderReasonTest {

    @Test
    public void testBuilderGettersAndSetters() {
        SurrenderReason built = SurrenderReason.builder()
                .description("test")
                .id("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getDescription());
        built.setDescription("test");
    }

}
