package org.egov.nationaldashboardingest.service;

import org.egov.nationaldashboardingest.repository.querybuilder.NSSStateListQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StateListDBTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private NSSStateListQuery nssStateListQuery;

    @InjectMocks
    private StateListDB stateListDB;

    @Test
    void aggregatesModulesByUlb() throws Exception {
        when(nssStateListQuery.getYesterdayDataQuery()).thenReturn("select");
        when(jdbcTemplate.query(eq("select"), any(RowMapper.class))).thenAnswer(invocation -> {
            RowMapper<?> mapper = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getString("state")).thenReturn("PB");
            when(rs.getString("module")).thenReturn("PT");
            when(rs.getString("ulb")).thenReturn("ulb1");
            mapper.mapRow(rs, 0);
            return List.of();
        });

        var map = stateListDB.findIfRecordExists();
        assertTrue(map.get("PB").get("ulb1").contains("PT"));
    }
}