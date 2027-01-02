package org.egov.pg.service.gateways.nttdata;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

@RunWith(MockitoJUnitRunner.class)
public class NttdataResponseTest {

    @Test
    public void testNoArgsConstructor() {
        assertNotNull(new NttdataResponse());
    }

    @Test
    public void testAllArgsConstructorAndGetters() {
        NttdataResponse obj = new NttdataResponse(true, "OTS0000", "ok", "TXN1", "317156",
                "100", "REF1", "SUCCESS", "00");
        assertNotNull(obj);
        assertEquals(Boolean.TRUE, obj.getSuccess());
        assertNotNull(obj.toString());
    }
}