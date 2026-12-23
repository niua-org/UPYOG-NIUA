package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(MockitoJUnitRunner.class)
public class PaginationContractTest {

    @Test
    public void testConstructorsAndDefaults() {
        assertEquals(500, PaginationContract.DEFAULT_PAGE_SIZE);
        assertEquals(0, PaginationContract.DEFAULT_PAGE_OFFSET);

        PaginationContract empty = new PaginationContract();
        empty.setCurrentPage(1);
        empty.setOffset(0);
        empty.setPageSize(10);
        empty.setTotalPages(1);
        empty.setTotalResults(1);
        assertEquals(Integer.valueOf(1), empty.getCurrentPage());

        assertEquals(10, Pagination.DEFAULT_PAGE_SIZE);
        assertEquals(0, Pagination.DEFAULT_PAGE_OFFSET);

        Pagination<String> page = new Pagination<>();
        page.setPageSize(20);
        page.setCurrentPage(2);
        page.setOffset(10);
        page.setTotalPages(5);
        page.setTotalResults(100);
        page.setPagedData(Collections.singletonList("x"));

        PaginationContract fromPage = new PaginationContract(page);
        assertEquals(Integer.valueOf(20), fromPage.getPageSize());
        assertEquals(Integer.valueOf(2), fromPage.getCurrentPage());
        assertNotNull(fromPage.toString());

        Pagination<Integer> otherType = new Pagination<>();
        otherType.setCurrentPage(2);
        page.setCurrentPage(2);
        page.equals(otherType);
        org.junit.Assert.assertFalse(page.equals(null));
        page.hashCode();
        Pagination<String> same = new Pagination<>();
        same.setPageSize(20);
        same.setCurrentPage(2);
        same.setOffset(10);
        same.setTotalPages(5);
        same.setTotalResults(100);
        same.setPagedData(Collections.singletonList("x"));
        page.equals(same);
    }
}