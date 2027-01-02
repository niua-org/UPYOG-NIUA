package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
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
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserPropertyRepositoryBranchCoverageTest {

    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock private KafkaProducer kafkaProducer;

    private UserPropertyRepository repository;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        FamilyConfiguration configuration = FamilyConfiguration.builder()
                .saveAssetPropertyTopic("save-ug-user-property")
                .assetSearchDefaultLimit(50)
                .assetSearchMaxLimit(100)
                .assetSearchDefaultOffset(0)
                .build();
        repository = new UserPropertyRepository(
                namedParameterJdbcTemplate, objectMapper, new UserPropertyQueryBuilder(configuration), kafkaProducer, configuration);
    }

    @Test
    void saveProperty_urbanNaturalKeyAndForeignIdGuard() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of("existing-urban-id"))
                .thenReturn(List.of("other-owner"));

        UrbanPropertyDetail urban = UrbanPropertyDetail.builder().upyogPropertyId("PT-100").build();
        UserProperty prop = UserProperty.builder()
                .userUuid("user-a")
                .tenantId("pg.citya")
                .urbanPropertyDetail(urban)
                .build();
        repository.saveProperty(prop);
        assertEquals("existing-urban-id", prop.getId());

        prop = UserProperty.builder().id("foreign-id").userUuid("user-b").tenantId("pg.citya").build();
        repository.saveProperty(prop);
        assertNotNull(prop.getId());
        assertEquals("user-b", prop.getUserUuid());
        verify(kafkaProducer, org.mockito.Mockito.atLeastOnce()).push(anyString(), anyMap());
    }

    @Test
    void findMethods_blankAndExceptionPaths() {
        assertNull(repository.findUserUuidByPropertyId(" "));
        assertNull(repository.findUrbanPropertyId(null, "PT"));
        assertNull(repository.findRuralPropertyId("u", " "));
        assertTrue(repository.findActiveLinkedUsersForUrbanProperty("", "PT").isEmpty());

        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("db"));
        assertNull(repository.findUrbanPropertyId("u", "PT-1"));
        assertThrows(CustomException.class, () -> repository.findActiveLinkedUsersForUrbanProperty("pg.citya", "PT-ERR"));
    }

    @Test
    void mapRowToUserProperty_viaReflection() throws SQLException {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("p_id", "pid");
        cols.put("p_user_uuid", "u");
        cols.put("p_tenant_id", "pg.citya");
        cols.put("p_locality_type", "URBAN");
        cols.put("p_ownership_type", "IND");
        cols.put("p_declaration_confirmed", false);
        cols.put("p_document_id", "doc1");
        cols.put("p_status", "ACTIVE");
        cols.put("p_additional_details", "{\"note\":\"x\"}");
        cols.put("p_created_by", "c");
        cols.put("p_created_time", 1L);
        cols.put("p_last_modified_by", "l");
        cols.put("p_last_modified_time", 2L);
        cols.put("r_property_record_id", "r1");
        cols.put("r_property_id", "RP");
        cols.put("r_tenant_id", "pg.citya");
        cols.put("r_gram_panchayat", "GP");
        cols.put("r_village_name", "V");
        cols.put("r_ward_number", "W");
        cols.put("r_property_address", "addr");
        cols.put("r_property_type", "TYPE");
        cols.put("r_property_usage", "USE");
        cols.put("r_survey_number", "S");
        cols.put("r_created_by", "c");
        cols.put("r_created_time", 1L);
        cols.put("r_last_modified_by", "l");
        cols.put("r_last_modified_time", 2L);
        cols.put("u_property_record_id", "u1");
        cols.put("u_tenant_id", "pg.citya");
        cols.put("u_upyog_property_id", "PT-1");
        cols.put("u_property_tax_amount", new BigDecimal("100"));
        cols.put("u_urban_address", "uaddr");
        cols.put("u_created_by", "c");
        cols.put("u_created_time", 1L);
        cols.put("u_last_modified_by", "l");
        cols.put("u_last_modified_time", 2L);

        UserProperty mapped = ReflectionTestUtils.invokeMethod(repository, "mapRowToUserProperty",
                MockResultSetSupport.resultSet(cols));
        assertEquals("pid", mapped.getId());
        assertNotNull(mapped.getUrbanPropertyDetail());
        assertNotNull(mapped.getRuralPropertyDetail());
        assertNotNull(mapped.getDocument());
    }

    @Test
    void searchRuralProperties_emptyAndWithOwners() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());
        assertTrue(repository.searchRuralProperties(RuralPropertySearchCriteria.builder().tenantId("pg.citya").build()).isEmpty());

        RuralPropertyDetail rural = RuralPropertyDetail.builder().propertyRecordId("r1").surveyNumber("S").build();
        UserProperty prop = UserProperty.builder().id("r1").userUuid("u").ruralPropertyDetail(rural).owners(List.of()).build();
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of(prop))
                .thenReturn(List.of(PropertyOwner.builder().id("o1").propertyId("r1").userUuid("u").active(true).build()));
        List<UserProperty> result = repository.searchRuralProperties(RuralPropertySearchCriteria.builder().userUuid("u").build());
        assertEquals(1, result.size());
        assertEquals(1, result.get(0).getOwners().size());
    }

    @Test
    void updatePropertyStatus_wrongOwnerReturnsFalse() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());
        assertFalse(repository.updatePropertyStatus("p1", "u", AssetConstants.STATUS_INACTIVE_UPPERCASE, "actor"));
    }

    @Test
    void findPropertiesByUserUuids_batchFailureReturnsEmpty() {
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenThrow(new RuntimeException("fail"));
        assertTrue(repository.findPropertiesByUserUuids(List.of("u1"), true).isEmpty());
    }

    @Test
    void normalizePropertyChildren_nullOwnersViaSave() {
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .assetSearchDefaultLimit(50).assetSearchMaxLimit(100).assetSearchDefaultOffset(0).build();
        UserPropertyRepository repoNoKafka = new UserPropertyRepository(
                namedParameterJdbcTemplate, objectMapper, new UserPropertyQueryBuilder(cfg));
        RuralPropertyDetail rural = RuralPropertyDetail.builder().surveyNumber("SN").gramPanchayat("G").villageName("V").build();
        UserProperty prop = UserProperty.builder()
                .userUuid("u")
                .tenantId("pg.citya")
                .createdBy("c")
                .ruralPropertyDetail(rural)
                .owners(null)
                .build();
        repoNoKafka.saveProperty(prop);
        assertNotNull(prop.getOwners());
        assertTrue(prop.getOwners().isEmpty());
    }

}