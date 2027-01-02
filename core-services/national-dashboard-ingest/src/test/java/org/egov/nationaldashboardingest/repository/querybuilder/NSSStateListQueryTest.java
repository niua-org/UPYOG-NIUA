package org.egov.nationaldashboardingest.repository.querybuilder;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NSSStateListQueryTest {

    @Test
    void buildsYesterdayQuery() {
        String sql = new NSSStateListQuery().getYesterdayDataQuery();
        assertTrue(sql.contains("nss_ingest_data"));
        assertTrue(sql.contains("WHERE"));
    }
}