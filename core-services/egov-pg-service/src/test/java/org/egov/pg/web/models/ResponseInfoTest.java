package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ResponseInfoTest {

    @Test
    public void testBuilderGettersAndSetters() {
        ResponseInfo built = ResponseInfo.builder()
                .apiId("test")
                .msgId("test")
                .resMsgId("test")
                .ver("test")
                .ts(1L)
                .build();
        assertNotNull(built);
        assertEquals("test", built.getApiId());
        built.setApiId("test");
    }

    @Test
    public void testStatusEnumFromValue() {
        assertNull(ResponseInfo.StatusEnum.fromValue("UNKNOWN"));
        assertEquals(ResponseInfo.StatusEnum.SUCCESSFUL, ResponseInfo.StatusEnum.fromValue("SUCCESSFUL"));
        assertEquals(ResponseInfo.StatusEnum.FAILED, ResponseInfo.StatusEnum.fromValue("FAILED"));
    }

}
