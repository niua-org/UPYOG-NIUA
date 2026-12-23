package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class UserInfoTest {

    @Test
    public void testBuilderGettersAndSetters() {
        UserInfo built = UserInfo.builder()
                .email("test")
                .mobile("test")
                .tenantId("test")
                .userName("test")
                .additionalroles(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getEmail());
        built.setEmail("test");
    }

}
