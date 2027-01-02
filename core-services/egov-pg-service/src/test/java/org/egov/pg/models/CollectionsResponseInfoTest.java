package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CollectionsResponseInfoTest {

    @Test
    public void testBuilderGettersAndSetters() {
        CollectionsResponseInfo built = CollectionsResponseInfo.builder()
                .apiId("test")
                .msgId("test")
                .resMsgId("test")
                .status("test")
                .ts("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getApiId());
        built.setApiId("test");
    }

}
