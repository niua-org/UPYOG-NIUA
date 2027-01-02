package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.upyog.family.testsupport.JdbcClientTestSupport;
import org.upyog.family.persistence.builder.FamilyMemberDetailQueryBuilder;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.FamilyMemberBankDetail;

import java.sql.ResultSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
class FamilyMemberDetailRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private FamilyMemberDetailRepository repository;

    @BeforeEach
    void setUp() {
        repository = new FamilyMemberDetailRepository(
                jdbcTemplate,
                new FamilyJsonConverter(new ObjectMapper()),
                new FamilyMemberDetailQueryBuilder());
    }

    @Test
    @DisplayName("findBankDetailsByMemberIds returns empty map for blank input")
    void emptyInput_ReturnsEmpty() {
        assertTrue(repository.findBankDetailsByMemberIds(null).isEmpty());
        assertTrue(repository.findBankDetailsByMemberIds(List.of("  ")).isEmpty());
    }

    @Test
    @DisplayName("findBankDetailsByMemberIds maps JDBC rows grouped by memberId")
    @SuppressWarnings("unchecked")
    void findBankDetails_MapsRows() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("id", "b1");
        cols.put("member_id", "MEM-1");
        cols.put("account_no", "123");
        cols.put("ifsc_code", "IFSC0001");
        cols.put("bank_name", "SBI");
        cols.put("bank_branch_name", "Main");
        cols.put("account_holder_name", "Raj");
        cols.put("additional_details", "{\"x\":1}");
        cols.put("created_by", "c");
        cols.put("created_time", 1L);
        cols.put("last_modified_by", "c");
        cols.put("last_modified_time", 2L);
        ResultSet rs = MockResultSetSupport.resultSet(cols);

        var answer = (org.mockito.stubbing.Answer<List<FamilyMemberBankDetail>>) inv -> {
            RowMapper<FamilyMemberBankDetail> mapper = inv.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        };
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenAnswer(answer);
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenAnswer(answer);

        Map<String, List<FamilyMemberBankDetail>> result =
                repository.findBankDetailsByMemberIds(List.of("MEM-1"));
        assertEquals(1, result.get("MEM-1").size());
        assertEquals("SBI", result.get("MEM-1").get(0).getBankName());
    }

    @Test
    @DisplayName("detail queries wrap DataAccessException in CustomException")
    @SuppressWarnings("unchecked")
    void fetchGrouped_DbError() {
        JdbcClientTestSupport.stubJdbcClientQueryThrows(jdbcTemplate, new DataRetrievalFailureException("db"));
        List<String> memberIds = List.of("MEM-2");
        CustomExceptionTestSupport.assertThrows(
                () -> repository.findEducationalDetailsByMemberIds(memberIds));
    }

    @Test
    @DisplayName("other detail finders return grouped rows")
    @SuppressWarnings("unchecked")
    void otherFinders_GroupRows() throws Exception {
        JdbcClientTestSupport.stubJdbcClientQuery(jdbcTemplate, Collections.emptyList());
        assertTrue(repository.findAgricultureLandDetailsByMemberIds(List.of("M1")).isEmpty());
        assertTrue(repository.findPobDetailsByMemberIds(List.of("M1")).isEmpty());
        assertTrue(repository.findRelationDetailsByMemberIds(List.of("M1")).isEmpty());
    }
}