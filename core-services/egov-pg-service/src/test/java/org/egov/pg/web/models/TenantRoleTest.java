package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class TenantRoleTest {

    @Test
    public void testBuilderGettersAndSetters() {
        TenantRole built = TenantRole.builder()
                .tenantId("test")
                .roles(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getTenantId());
        built.setTenantId("test");
    }

}
