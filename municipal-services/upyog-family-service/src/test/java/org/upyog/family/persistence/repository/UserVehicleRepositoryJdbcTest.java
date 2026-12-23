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
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.builder.UserVehicleQueryBuilder;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;

import java.sql.ResultSet;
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
class UserVehicleRepositoryJdbcTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private KafkaProducer kafkaProducer;

    private UserVehicleRepository repository;

    @BeforeEach
    void setUp() {
        FamilyConfiguration configuration = FamilyConfiguration.builder()
                .saveAssetVehicleTopic("save-ug-user-vehicle")
                .assetSearchDefaultLimit(50)
                .assetSearchMaxLimit(100)
                .assetSearchDefaultOffset(0)
                .build();
        repository = new UserVehicleRepository(
                namedParameterJdbcTemplate,
                new ObjectMapper(),
                new UserVehicleQueryBuilder(configuration),
                kafkaProducer,
                configuration);
    }

    @Test
    @DisplayName("saveVehicle deduplicates by registration number and parses purchase dates")
    void saveVehicle_DedupAndDates() {
        when(namedParameterJdbcTemplate.query(
                eq(UserVehicleQueryBuilder.SELECT_ACTIVE_VEHICLE_ID_BY_USER_AND_NUMBER_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("veh-existing"));

        UserVehicle v1 = UserVehicle.builder().userUuid("u1").vehicleNumber("DL01AB1234").purchaseDate("01-01-2020").build();
        repository.saveVehicle(v1);
        assertEquals("veh-existing", v1.getId());

        UserVehicle v2 = UserVehicle.builder().id("veh-1").userUuid("u1").vehicleNumber("DL02CD5678").purchaseDate("1700000000000").build();
        when(namedParameterJdbcTemplate.query(
                eq(UserVehicleQueryBuilder.SELECT_VEHICLE_USER_UUID_BY_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("other"));
        repository.saveVehicle(v2);
        assertNotNull(v2.getId());
        verify(kafkaProducer, org.mockito.Mockito.atLeastOnce()).push(anyString(), any());
    }

    @Test
    @DisplayName("lookup helpers and search map rows")
    @SuppressWarnings("unchecked")
    void lookupsAndSearch() throws Exception {
        assertNull(repository.findVehicleIdByUserAndNumber(null, "x"));
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertNull(repository.findActiveOwnerByVehicleNumber("DL01"));
        assertNull(repository.findUserUuidByVehicleId("veh-1"));

        ResultSet rs = vehicleRow();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserVehicle> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });

        assertNotNull(repository.findVehicleById("veh-1"));
        assertFalse(repository.searchVehicles(VehicleSearchCriteria.builder().userUuid("u1").build()).isEmpty());
        assertFalse(repository.findVehiclesByUserUuid("u1", true).isEmpty());
        Map<String, List<UserVehicle>> batch = repository.findVehiclesByUserUuids(List.of("u1"), true);
        assertEquals(1, batch.get("u1").size());
        assertTrue(repository.findVehiclesByUserUuid("  ").isEmpty());
    }

    private static ResultSet vehicleRow() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("v_id", "veh-1");
        cols.put("v_user_uuid", "u1");
        cols.put("v_tenant_id", "pg.citya");
        cols.put("v_vehicle_number", "DL01AB1234");
        cols.put("v_vehicle_type", "CAR");
        cols.put("v_fuel_type", "PETROL");
        cols.put("v_maker_model", "Honda");
        cols.put("v_category", "LMV");
        cols.put("v_validation_source", "VAAHAN");
        cols.put("v_purchase_date", java.sql.Date.valueOf("2020-01-01"));
        cols.put("v_is_verified", true);
        cols.put("v_rc_doc_id", "doc-1");
        cols.put("v_status", "ACTIVE");
        cols.put("v_additional_details", "{\"k\":1}");
        cols.put("v_created_by", "c");
        cols.put("v_created_time", 1L);
        cols.put("v_last_modified_by", "c");
        cols.put("v_last_modified_time", 2L);
        ResultSet rs = MockResultSetSupport.resultSet(cols);
        org.mockito.Mockito.lenient().when(rs.getDate("v_purchase_date")).thenReturn(java.sql.Date.valueOf("2020-01-01"));
        return rs;
    }
}