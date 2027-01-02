package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class InstrumentTypePropertyTest {

    @Test
    public void testBuilderGettersAndSetters() {
        InstrumentTypeProperty built = InstrumentTypeProperty.builder()
                .reconciledOncreate(true)
                .build();
        assertNotNull(built);
        assertEquals(true, built.getReconciledOncreate());
        built.setReconciledOncreate(true);
    }

}
