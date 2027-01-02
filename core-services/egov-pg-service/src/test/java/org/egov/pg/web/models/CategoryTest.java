package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CategoryTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(5, Category.values().length);
        assertNotNull(Category.valueOf("OTP"));
        assertNotNull(Category.valueOf("TRANSACTION"));
        assertNotNull(Category.valueOf("PROMOTION"));
        assertNotNull(Category.valueOf("NOTIFICATION"));
        assertNotNull(Category.valueOf("OTHERS"));
    }

    @Test
    public void testFromValue() {
        assertEquals(Category.OTP, Category.fromValue("OTP"));
        assertEquals(Category.TRANSACTION, Category.fromValue("TRANSACTION"));
        assertEquals(Category.PROMOTION, Category.fromValue("PROMOTION"));
        assertEquals(Category.NOTIFICATION, Category.fromValue("NOTIFICATION"));
        assertEquals(Category.OTHERS, Category.fromValue("OTHERS"));
        assertNull(Category.fromValue("UNKNOWN_VALUE_XYZ"));
    }

    @Test
    public void testToString() {
        assertNotNull(Category.OTP.toString());
    }

}
