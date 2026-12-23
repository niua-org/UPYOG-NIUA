package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PgDetailRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        PgDetailRequest built = PgDetailRequest.builder()
                .pgDetail(java.util.Collections.emptyList())
                .requestInfo(new org.egov.common.contract.request.RequestInfo())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getPgDetail());
        built.setPgDetail(java.util.Collections.emptyList());
    }

}
