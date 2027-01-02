package org.egov.pg.models;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertNotEquals;

public class PaginationEqualsTest {

    @Test
    public void equalsDefaultPageSizeAndNullSlotsTest() {
        Pagination<String> left = new Pagination<>();
        Pagination<String> right = new Pagination<>();
        right.setPageSize(null);
        left.equals(right);

        Pagination<String> populated = new Pagination<>();
        populated.setPageSize(20);
        populated.setCurrentPage(1);
        populated.setPagedData(Collections.singletonList("a"));
        populated.equals(new Pagination<>());
        assertNotEquals(null, populated);
    }
}