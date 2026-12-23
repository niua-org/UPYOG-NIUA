package org.egov.nationaldashboardingest.repository;

import org.egov.nationaldashboardingest.repository.querybuilder.NSSQueryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class IngestDataRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private NSSQueryBuilder queryBuilder;

    @InjectMocks
    private IngestDataRepository repository;

    @Test
    void findsWhetherRecordsExist() {
        when(queryBuilder.getNSSSearchQuery(anyList(), anyList())).thenReturn("select");
        when(jdbcTemplate.queryForObject(eq("select"), any(Object[].class), eq(Boolean.class))).thenReturn(true);
        assertTrue(repository.findIfRecordExists(List.of("k1")));
    }
}