package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class BusinessDetailsRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        BusinessDetailsRequest built = BusinessDetailsRequest.builder()
                .tenantId("test")
                .businessCodes(java.util.Collections.emptyList())
                .requestInfo(new org.egov.common.contract.request.RequestInfo())
                .build();
        assertNotNull(built);
        assertEquals("test", built.getTenantId());
        built.setTenantId("test");
    }

}
