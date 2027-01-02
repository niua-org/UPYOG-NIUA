package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class SMSRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        SMSRequest built = SMSRequest.builder()
                .message("test")
                .mobileNumber("test")
                .expiryTime(1L)
                .build();
        assertNotNull(built);
        assertEquals("test", built.getMessage());
    }

    @Test
    public void testToString() {
        assertNotNull(SMSRequest.builder().build().toString());
    }

}
