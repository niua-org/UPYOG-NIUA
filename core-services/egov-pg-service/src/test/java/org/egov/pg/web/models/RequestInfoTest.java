package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class RequestInfoTest {

    @Test
    public void testBuilderGettersAndSetters() {
        RequestInfo built = RequestInfo.builder()
                .action("test")
                .apiId("test")
                .authToken("test")
                .correlationId("test")
                .did("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getAction());
        built.setAction("test");
    }

}
