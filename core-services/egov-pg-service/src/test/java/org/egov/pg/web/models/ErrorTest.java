package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ErrorTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Error built = Error.builder()
                .code("test")
                .description("test")
                .message("test")
                .params(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getCode());
        built.setCode("test");
    }

}
