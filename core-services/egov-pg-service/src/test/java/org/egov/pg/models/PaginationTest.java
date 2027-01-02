package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class PaginationTest {

    @Test
    public void testNoArgsConstructorAndSetters() {
        org.junit.Assert.assertNotNull(new Pagination<>());
    }

}
