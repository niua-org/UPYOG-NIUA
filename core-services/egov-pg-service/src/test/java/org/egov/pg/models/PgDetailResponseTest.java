package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class PgDetailResponseTest {

    @Test
    public void testBuilderGettersAndSetters() {
        PgDetailResponse built = PgDetailResponse.builder()
                .pgDetail(java.util.Collections.emptyList())
                .build();
        assertNotNull(built);
        assertEquals(java.util.Collections.emptyList(), built.getPgDetail());
        built.setPgDetail(java.util.Collections.emptyList());
    }

    @Test
    public void testToString() {
        assertNotNull(PgDetailResponse.builder().build().toString());
    }

}
