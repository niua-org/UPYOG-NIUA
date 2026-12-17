package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.builder.UserVehicleQueryBuilder;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserVehicleRepositoryTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Mock
    private KafkaProducer kafkaProducer;

    @Mock
    private FamilyConfiguration configuration;

    private UserVehicleQueryBuilder queryBuilder;
    private ObjectMapper objectMapper;
    private UserVehicleRepository vehicleRepository;

    @BeforeEach
    void setUp() {
        queryBuilder = new UserVehicleQueryBuilder();
        objectMapper = new ObjectMapper();
        vehicleRepository = new UserVehicleRepository(namedParameterJdbcTemplate, objectMapper, queryBuilder, kafkaProducer, configuration);
    }

    @Test
    @DisplayName("saveVehicle should push fuel_type, category, and normalized purchaseDate payload to Kafka persister topic")
    void testSaveVehicle_BindsFuelTypeAndCategory() {
        when(configuration.getSaveAssetVehicleTopic()).thenReturn("save-ug-user-vehicle");

        UserVehicle vehicle = UserVehicle.builder()
                .id("veh-uuid-1")
                .userUuid("user-uuid-1")
                .tenantId("pg.citya")
                .vehicleNumber("PB02AB1234")
                .purchaseDate("15-05-2024")
                .vehicleType("4_WHEELER")
                .makerModel("Tata Nexon EV")
                .fuelType("ELECTRIC")
                .category("LMV")
                .build();

        vehicleRepository.saveVehicle(vehicle);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(kafkaProducer, times(1)).push(eq("save-ug-user-vehicle"), payloadCaptor.capture());

        Map<String, Object> payload = payloadCaptor.getValue();
        assertNotNull(payload.get("auditId"));
        UserVehicle pushedVehicle = (UserVehicle) payload.get("Vehicle");
        assertEquals("ELECTRIC", pushedVehicle.getFuelType());
        assertEquals("LMV", pushedVehicle.getCategory());
        assertEquals("PB02AB1234", pushedVehicle.getVehicleNumber());
        assertEquals("Tata Nexon EV", pushedVehicle.getMakerModel());
        assertEquals("2024-05-15", pushedVehicle.getPurchaseDate());
    }

    @Test
    @DisplayName("findVehiclesByUserUuid should return empty list when userUuid is blank")
    void testFindVehiclesByUserUuid_BlankUserUuid() {
        List<UserVehicle> result = vehicleRepository.findVehiclesByUserUuid("  ");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("findVehicleById should return null when id is blank")
    void testFindVehicleById_BlankId() {
        UserVehicle result = vehicleRepository.findVehicleById("  ");
        assertNull(result);
    }

    @Test
    @DisplayName("searchVehicles should execute query and return list")
    void testSearchVehicles_ExecutesQuery() {
        VehicleSearchCriteria criteria = VehicleSearchCriteria.builder()
                .userUuid("user-uuid-1")
                .build();
        List<UserVehicle> result = vehicleRepository.searchVehicles(criteria);
        assertNotNull(result);
    }

    @Test
    @DisplayName("findActiveOwnerByVehicleNumber should return null when vehicleNumber is blank")
    void testFindActiveOwnerByVehicleNumber_BlankNumber() {
        String owner = vehicleRepository.findActiveOwnerByVehicleNumber("  ");
        assertNull(owner);
    }
}
