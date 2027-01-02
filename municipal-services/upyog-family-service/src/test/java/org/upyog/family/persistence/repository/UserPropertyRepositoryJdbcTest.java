package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UrbanPropertyDetail;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.persistence.builder.UserPropertyQueryBuilder;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserPropertyRepositoryJdbcTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private KafkaProducer kafkaProducer;

    private UserPropertyQueryBuilder queryBuilder;
    private ObjectMapper objectMapper;
    private UserPropertyRepository repository;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        FamilyConfiguration configuration = FamilyConfiguration.builder()
                .saveAssetPropertyTopic("save-ug-user-property")
                .assetSearchDefaultLimit(50)
                .assetSearchMaxLimit(100)
                .assetSearchDefaultOffset(0)
                .build();
        queryBuilder = new UserPropertyQueryBuilder(configuration);
        repository = new UserPropertyRepository(namedParameterJdbcTemplate, objectMapper, queryBuilder, kafkaProducer, configuration);
    }

    @Test
    @DisplayName("saveProperty deduplicates urban and rural natural keys and blocks foreign property id reuse")
    void saveProperty_DedupAndOwnership() {
        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_URBAN_PROPERTY_RECORD_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("existing-urban"));

        UserProperty urban = UserProperty.builder()
                .userUuid("user-1")
                .tenantId("pg.citya")
                .urbanPropertyDetail(UrbanPropertyDetail.builder().upyogPropertyId("PT-1").build())
                .build();
        repository.saveProperty(urban);
        assertEquals("existing-urban", urban.getId());

        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_RURAL_PROPERTY_RECORD_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("existing-rural"));

        UserProperty rural = UserProperty.builder()
                .userUuid("user-1")
                .tenantId("pg.citya")
                .ruralPropertyDetail(RuralPropertyDetail.builder().surveyNumber("S-1").build())
                .build();
        repository.saveProperty(rural);
        assertEquals("existing-rural", rural.getId());

        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_PROPERTY_USER_UUID_BY_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("other-user"));

        UserProperty foreign = UserProperty.builder()
                .id("prop-foreign")
                .userUuid("user-1")
                .build();
        repository.saveProperty(foreign);
        assertNotNull(foreign.getId());
        assertNotEquals("prop-foreign", foreign.getId());
        verify(kafkaProducer, atLeastOnce()).push(anyString(), any());
    }

    @Test
    @DisplayName("normalizePropertyChildren assigns owner IDs from lookup and generates new IDs on failures")
    @SuppressWarnings("unchecked")
    void saveProperty_NormalizesOwners() {
        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_PROPERTY_OWNER_ID_BY_PROPERTY_AND_USER_SQL),
                anyMap(),
                any(RowMapper.class))).thenReturn(List.of("owner-row-1"));

        PropertyOwner owner = PropertyOwner.builder().userUuid("u-owner").build();
        UserProperty property = UserProperty.builder()
                .id("prop-1")
                .userUuid("user-1")
                .tenantId("pg.citya")
                .createdBy("actor")
                .owners(new java.util.ArrayList<>(java.util.Arrays.asList(owner, null)))
                .build();
        repository.saveProperty(property);
        assertEquals("owner-row-1", owner.getId());
        assertNotNull(owner.getAuditId());
    }

    @Test
    @DisplayName("lookup helpers return null on blank input or query failures")
    @SuppressWarnings("unchecked")
    void lookupHelpers_NullAndFailures() {
        assertNull(repository.findUserUuidByPropertyId(null));
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertNull(repository.findUserUuidByPropertyId("prop-1"));
        assertNull(repository.findUrbanPropertyId("user", "PT"));
        assertNull(repository.findRuralPropertyId("user", "S"));
    }

    @Test
    @DisplayName("findPropertiesByUserUuid hydrates owners and supports urban+rural mapping")
    @SuppressWarnings("unchecked")
    void findPropertiesByUserUuid_Hydrates() throws Exception {
        ResultSet propertyRs = propertyResultSet();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserProperty> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(propertyRs, 0));
                })
                .thenAnswer(inv -> {
                    RowMapper<PropertyOwner> mapper = inv.getArgument(2);
                    Map<String, Object> ownerCols = new LinkedHashMap<>();
                    ownerCols.put("id", "o1");
                    ownerCols.put("property_id", "prop-1");
                    ownerCols.put("tenant_id", "pg.citya");
                    ownerCols.put("owner_type", "INDIVIDUAL");
                    ownerCols.put("user_uuid", "user-1");
                    ownerCols.put("active", true);
                    ownerCols.put("additional_details", "{\"k\":1}");
                    ownerCols.put("created_by", "c");
                    ownerCols.put("created_time", 1L);
                    ownerCols.put("last_modified_by", "c");
                    ownerCols.put("last_modified_time", 2L);
                    ResultSet ownerRs = MockResultSetSupport.resultSet(ownerCols);
                    return List.of(mapper.mapRow(ownerRs, 0));
                });

        List<UserProperty> props = repository.findPropertiesByUserUuid("user-1", true);
        assertEquals(1, props.size());
        assertEquals(1, props.get(0).getOwners().size());
        assertNotNull(props.get(0).getUrbanPropertyDetail());
        assertNotNull(props.get(0).getRuralPropertyDetail());
    }

    @Test
    @DisplayName("searchRuralProperties returns empty list when JDBC returns no rows")
    @SuppressWarnings("unchecked")
    void searchRuralProperties_Empty() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());
        assertTrue(repository.searchRuralProperties(RuralPropertySearchCriteria.builder().build()).isEmpty());
    }

    @Test
    @DisplayName("updatePropertyStatus returns false for ownership mismatch")
    @SuppressWarnings("unchecked")
    void updatePropertyStatus_OwnershipGuard() throws Exception {
        ResultSet rs = ruralOnlyResultSet();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenAnswer(inv -> {
                    RowMapper<UserProperty> mapper = inv.getArgument(2);
                    return List.of(mapper.mapRow(rs, 0));
                });
        assertFalse(repository.updatePropertyStatus("prop-1", "other-user", "INACTIVE", "actor"));
    }

    @Test
    @DisplayName("findPropertiesByUserUuids returns empty map on batch failure")
    @SuppressWarnings("unchecked")
    void findPropertiesByUserUuids_Failure() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertTrue(repository.findPropertiesByUserUuids(List.of("u1"), true).isEmpty());
    }

    @Test
    @DisplayName("findActiveLinkedUsersForUrbanProperty maps linked users")
    @SuppressWarnings("unchecked")
    void findActiveLinkedUsersForUrbanProperty_Success() throws Exception {
        Map<String, Object> linkedCols = new LinkedHashMap<>();
        linkedCols.put(AssetConstants.COL_USER_UUID, "linked-user");
        linkedCols.put(AssetConstants.COL_PROPERTY_RECORD_ID, "rec-1");
        linkedCols.put(AssetConstants.COL_OWNERSHIP_TYPE, "INDIVIDUAL");
        ResultSet rs = MockResultSetSupport.resultSet(linkedCols);
        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_LINKED_USERS_BY_UPYOG_PROPERTY_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenAnswer(inv -> {
            RowMapper<Map<String, Object>> mapper = inv.getArgument(2);
            return List.of(mapper.mapRow(rs, 0));
        });
        List<Map<String, Object>> linked = repository.findActiveLinkedUsersForUrbanProperty("pg.citya", "PT-1");
        assertEquals(1, linked.size());
        assertEquals("linked-user", linked.get(0).get(AssetConstants.JSON_KEY_USER_UUID));
    }

    @Test
    @DisplayName("findActiveLinkedUsersForUrbanProperty fails closed on DB errors")
    @SuppressWarnings("unchecked")
    void findActiveLinkedUsersForUrbanProperty_DbError() {
        when(namedParameterJdbcTemplate.query(
                eq(UserPropertyQueryBuilder.SELECT_LINKED_USERS_BY_UPYOG_PROPERTY_ID_SQL),
                anyMap(),
                any(RowMapper.class))).thenThrow(new RuntimeException("down"));
        CustomException ex = org.junit.jupiter.api.Assertions.assertThrows(CustomException.class,
                () -> repository.findActiveLinkedUsersForUrbanProperty("pg.citya", "PT-1"));
        assertEquals(AssetConstants.ERROR_PROPERTY_SERVICE_ERROR, ex.getCode());
    }

    private static ResultSet propertyResultSet() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("p_id", "prop-1");
        cols.put("p_user_uuid", "user-1");
        cols.put("p_tenant_id", "pg.citya");
        cols.put("p_locality_type", "MIXED");
        cols.put("p_ownership_type", "INDIVIDUAL");
        cols.put("p_declaration_confirmed", true);
        cols.put("p_document_id", "doc-1");
        cols.put("p_status", AssetConstants.STATUS_ACTIVE_UPPERCASE);
        cols.put("p_additional_details", "{\"note\":\"x\"}");
        cols.put("p_created_by", "c");
        cols.put("p_created_time", 1L);
        cols.put("p_last_modified_by", "c");
        cols.put("p_last_modified_time", 2L);
        cols.put("r_property_record_id", "r1");
        cols.put("r_property_id", "RP-1");
        cols.put("r_tenant_id", "pg.citya");
        cols.put("r_gram_panchayat", "GP");
        cols.put("r_village_name", "V");
        cols.put("r_ward_number", "1");
        cols.put("r_property_address", "addr");
        cols.put("r_property_type", "HOUSE");
        cols.put("r_property_usage", "RES");
        cols.put("r_survey_number", "S-1");
        cols.put("r_created_by", "c");
        cols.put("r_created_time", 1L);
        cols.put("r_last_modified_by", "c");
        cols.put("r_last_modified_time", 2L);
        cols.put("u_property_record_id", "u1");
        cols.put("u_tenant_id", "pg.citya");
        cols.put("u_upyog_property_id", "PT-1");
        cols.put("u_property_tax_amount", new BigDecimal("100"));
        cols.put("u_urban_address", "urban");
        cols.put("u_created_by", "c");
        cols.put("u_created_time", 1L);
        cols.put("u_last_modified_by", "c");
        cols.put("u_last_modified_time", 2L);
        return MockResultSetSupport.resultSet(cols);
    }

    private static ResultSet ruralOnlyResultSet() throws Exception {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("p_id", "prop-1");
        cols.put("p_user_uuid", "owner-1");
        cols.put("p_tenant_id", "pg.citya");
        cols.put("p_locality_type", "RURAL");
        cols.put("p_ownership_type", "INDIVIDUAL");
        cols.put("p_declaration_confirmed", false);
        cols.put("p_document_id", null);
        cols.put("p_status", AssetConstants.STATUS_ACTIVE_UPPERCASE);
        cols.put("p_additional_details", "broken-json");
        cols.put("p_created_by", "c");
        cols.put("p_created_time", 1L);
        cols.put("p_last_modified_by", "c");
        cols.put("p_last_modified_time", 2L);
        cols.put("r_property_record_id", "r1");
        cols.put("r_property_id", "RP-1");
        cols.put("r_tenant_id", "pg.citya");
        cols.put("r_gram_panchayat", "GP");
        cols.put("r_village_name", "V");
        cols.put("r_ward_number", "1");
        cols.put("r_property_address", "addr");
        cols.put("r_property_type", "HOUSE");
        cols.put("r_property_usage", "RES");
        cols.put("r_survey_number", "S-1");
        cols.put("r_created_by", "c");
        cols.put("r_created_time", 1L);
        cols.put("r_last_modified_by", "c");
        cols.put("r_last_modified_time", 2L);
        cols.put("u_property_record_id", null);
        return MockResultSetSupport.resultSet(cols);
    }
}