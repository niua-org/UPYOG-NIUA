package org.egov.pg.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.util.Collections;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertTrue;

public class UtilsTest {

    @Test
    public void formatAmtAsRupeeTest() {
        assertEquals("100.00", Utils.formatAmtAsRupee("100"));
        assertEquals("0.50", Utils.formatAmtAsRupee("0.5"));
    }

    @Test
    public void formatAmtAsPaiseTest() {
        assertEquals("10000", Utils.formatAmtAsPaise("100"));
        assertEquals("50", Utils.formatAmtAsPaise("0.5"));
    }

    @Test
    public void convertPaiseToRupeeTest() {
        assertEquals("100.00", Utils.convertPaiseToRupee("10000"));
        assertEquals("1.23", Utils.convertPaiseToRupee("123"));
    }

    @Test
    public void convertObjectToStringTest() throws Exception {
        String json = Utils.convertObjectToString(new ObjectMapper(), Collections.singletonMap("a", 1));
        assertTrue(json.contains("a"));
    }
}