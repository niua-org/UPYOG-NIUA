package org.egov.pg.models.enums;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class CollectionTypeTest {

    @Test
    public void testValuesAndValueOf() {
        assertEquals(3, CollectionType.values().length);
        assertNotNull(CollectionType.valueOf("COUNTER"));
        assertNotNull(CollectionType.valueOf("FIELD"));
        assertNotNull(CollectionType.valueOf("ONLINE"));
    }

    @Test
    public void testFromValue() {
        assertEquals(CollectionType.COUNTER, CollectionType.fromValue("COUNTER"));
        assertEquals(CollectionType.FIELD, CollectionType.fromValue("FIELD"));
        assertEquals(CollectionType.ONLINE, CollectionType.fromValue("ONLINE"));
        assertNull(CollectionType.fromValue("UNKNOWN_VALUE_XYZ"));
    }

    @Test
    public void testGetValue() {
        assertNotNull(CollectionType.COUNTER.getValue());
    }

    @Test
    public void testToString() {
        assertNotNull(CollectionType.COUNTER.toString());
    }

}
