package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import java.math.BigDecimal;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentTest {

    @Test
    public void testBuilderGettersAndSetters() {
        Instrument built = Instrument.builder()
                .branchName("test")
                .drawer("test")
                .id("test")
                .instrumentNumber("test")
                .payee("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getBranchName());
        built.setBranchName("test");
    }

    @Test
    public void testToString() {
        assertNotNull(Instrument.builder().build().toString());
    }

}
