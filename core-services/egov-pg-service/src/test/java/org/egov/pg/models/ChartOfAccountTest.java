package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class ChartOfAccountTest {

    @Test
    public void testNoArgsConstructorAndSetters() {
        ChartOfAccount obj = new ChartOfAccount();
        obj.setDesciption("test");
        assertEquals("test", obj.getDesciption());
    }

}
