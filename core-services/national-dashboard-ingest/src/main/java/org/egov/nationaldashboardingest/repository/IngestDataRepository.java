package org.egov.nationaldashboardingest.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.repository.querybuilder.NSSQueryBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Repository
@RequiredArgsConstructor
public class IngestDataRepository {

    private final JdbcTemplate jdbcTemplate;
    private final NSSQueryBuilder queryBuilder;

    public Boolean findIfRecordExists(List<String> keyDataToSearch) {
        List<Object> preparedStmtList = new ArrayList<>();
        String sql = queryBuilder.getNSSSearchQuery(keyDataToSearch, preparedStmtList);
        log.info("Verification query: {}", sql);
        return jdbcTemplate.query(sql, rs -> {
            if (rs.next()) {
                return rs.getBoolean(1);
            }
            return null;
        }, preparedStmtList.toArray());
    }
}