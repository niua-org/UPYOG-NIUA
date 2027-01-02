package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class RoleTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Role built = Role.builder()
                .description("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getDescription());
        built.setDescription("test");
    }

}
