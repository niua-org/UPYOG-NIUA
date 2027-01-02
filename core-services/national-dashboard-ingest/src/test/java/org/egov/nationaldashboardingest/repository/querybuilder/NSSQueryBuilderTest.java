package org.egov.nationaldashboardingest.repository.querybuilder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NSSQueryBuilderTest {

    private final NSSQueryBuilder builder = new NSSQueryBuilder();

    @Test
    void buildsSearchQueryWithPreparedParameters() {
        List<Object> params = new ArrayList<>();
        String sql = builder.getNSSSearchQuery(List.of("a", "b"), params);
        assertTrue(sql.contains("datakey"));
        assertEquals(List.of("a", "b"), params);
    }
}