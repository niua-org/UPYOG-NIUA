package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ErrorResTest {

    @Test
    public void testBuilderGettersAndSetters() {
        ErrorRes built = ErrorRes.builder()
                .errors(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getErrors());
        built.setErrors(java.util.Collections.emptyList());
    }

}
