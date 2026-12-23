package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentVoucherTest {

    @Test
    public void testBuilderGettersAndSetters() {
        InstrumentVoucher built = InstrumentVoucher.builder()
                .voucherHeaderId("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getVoucherHeaderId());
        built.setVoucherHeaderId("test");
    }

}
