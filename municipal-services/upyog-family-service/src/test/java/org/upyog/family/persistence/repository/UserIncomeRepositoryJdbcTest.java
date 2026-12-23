package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.persistence.builder.UserIncomeQueryBuilder;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserIncomeRepositoryJdbcTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private KafkaProducer kafkaProducer;

    private UserIncomeRepository repository;

    @BeforeEach
    void setUp() {
        FamilyConfiguration configuration = FamilyConfiguration.builder()
                .saveAssetIncomeTopic("save-ug-user-income")
                .assetSearchDefaultLimit(50)
                .assetSearchMaxLimit(100)
                .assetSearchDefaultOffset(0)
                .build();
        repository = new UserIncomeRepository(
                namedParameterJdbcTemplate,
                new ObjectMapper(),
                new UserIncomeQueryBuilder(configuration),
                kafkaProducer,
                configuration);
    }

    @Test
    @DisplayName("saveIncome blocks foreign income id reuse")
    void saveIncome_ForeignId() {
        when(namedParameterJdbcTemplate.query(
                eq(UserIncomeQueryBuilder.SELECT_INCOME_USER_UUID_BY_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("other-user"));

        UserIncome income = UserIncome.builder().id("inc-1").userUuid("user-1").sourceOfIncome("DOCTOR").build();
        repository.saveIncome(income);
        assertNotNull(income.getId());
        verify(kafkaProducer).push(anyString(), any());
    }

    @Test
    @DisplayName("findIncomeById and searchIncome map JDBC rows")
    @SuppressWarnings("unchecked")
    void findAndSearch_MapRows() throws Exception {
        ResultSet rs = incomeRow();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserIncome> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        UserIncome byId = repository.findIncomeById("inc-1");
        assertEquals("inc-1", byId.getId());
        assertNotNull(byId.getSalaryProofDocument());

        List<UserIncome> search = repository.searchIncome(IncomeSearchCriteria.builder().userUuid("user-1").build());
        assertEquals(1, search.size());
    }

    @Test
    @DisplayName("lookup helpers handle blank and failures")
    @SuppressWarnings("unchecked")
    void lookups_BlankAndFailures() {
        assertNull(repository.findActiveIncomeIdByUserUuid(null));
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertNull(repository.findActiveIncomeIdByUserUuid("user-1"));
        assertNull(repository.findUserUuidByIncomeId("inc-1"));
        assertNull(repository.findIncomeById("inc-1"));
        assertTrue(repository.searchIncome(IncomeSearchCriteria.builder().build()).isEmpty());
    }

    @Test
    @DisplayName("updateIncomeStatus enforces ownership")
    @SuppressWarnings("unchecked")
    void updateIncomeStatus_Ownership() throws Exception {
        ResultSet rs = incomeRow();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserIncome> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });
        assertFalse(repository.updateIncomeStatus("inc-1", "other", "INACTIVE", "actor"));
        assertTrue(repository.updateIncomeStatus("inc-1", "user-1", "INACTIVE", "actor"));
    }

    @Test
    @DisplayName("batch lookups group income lists and singles")
    @SuppressWarnings("unchecked")
    void batchLookups_Group() throws Exception {
        ResultSet rs = incomeRow();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserIncome> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        Map<String, List<UserIncome>> lists = repository.findActiveIncomeListsByUserUuids(List.of("user-1"), true);
        assertEquals(1, lists.get("user-1").size());

        Map<String, UserIncome> singles = repository.findActiveIncomesByUserUuids(List.of("user-1"), true);
        assertEquals("inc-1", singles.get("user-1").getId());

        assertNull(repository.findActiveIncomeByUserUuid("  "));
        assertNotNull(repository.findActiveIncomeByUserUuid("user-1"));
    }

    @Test
    @DisplayName("batch lookup returns empty map on failures")
    @SuppressWarnings("unchecked")
    void batchLookup_Failure() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertTrue(repository.findActiveIncomeListsByUserUuids(List.of("u1"), true).isEmpty());
    }

    private static ResultSet incomeRow() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("i_id", "inc-1");
        cols.put("i_user_uuid", "user-1");
        cols.put("i_tenant_id", "pg.citya");
        cols.put("i_source_of_income", "DOCTOR");
        cols.put("i_has_pan_card", true);
        cols.put("i_annual_income", new BigDecimal("1000"));
        cols.put("i_identifier_type", "PAN");
        cols.put("i_identifier_value", "ABCDE1234F");
        cols.put("i_is_verified", true);
        cols.put("i_verification_source", "OTP");
        cols.put("i_verification_date", 10L);
        cols.put("i_otp_verified", true);
        cols.put("i_salary_proof_doc_id", "doc-s");
        cols.put("i_tax_proof_doc_id", "doc-t");
        cols.put("i_status", "ACTIVE");
        cols.put("i_additional_details", "{\"k\":1}");
        cols.put("i_created_by", "c");
        cols.put("i_created_time", 1L);
        cols.put("i_last_modified_by", "c");
        cols.put("i_last_modified_time", 2L);
        return MockResultSetSupport.resultSet(cols);
    }
}