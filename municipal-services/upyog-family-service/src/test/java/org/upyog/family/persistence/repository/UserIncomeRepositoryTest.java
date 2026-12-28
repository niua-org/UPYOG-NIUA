package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.persistence.builder.UserIncomeQueryBuilder;
import org.upyog.family.util.KafkaProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests verifying persistence and retrieval operations in {@link UserIncomeRepository}.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
class UserIncomeRepositoryTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Mock
    private KafkaProducer kafkaProducer;

    @Mock
    private FamilyConfiguration configuration;

    private UserIncomeQueryBuilder queryBuilder;
    private ObjectMapper objectMapper;
    private UserIncomeRepository incomeRepository;

    @BeforeEach
    void setUp() {
        queryBuilder = new UserIncomeQueryBuilder();
        objectMapper = new ObjectMapper();
        incomeRepository = new UserIncomeRepository(namedParameterJdbcTemplate, objectMapper, queryBuilder, kafkaProducer, configuration);
    }

    @Test
    @DisplayName("findActiveIncomeByUserUuid should return null when userUuid is blank")
    void testFindActiveIncomeByUserUuid_BlankUserUuid() {
        assertNull(incomeRepository.findActiveIncomeByUserUuid(null));
        assertNull(incomeRepository.findActiveIncomeByUserUuid("  "));
    }

    @Test
    @DisplayName("saveIncome should publish income payload and auditId to Kafka persister topic")
    void testSaveIncome_PersistsData() {
        when(configuration.getSaveAssetIncomeTopic()).thenReturn("save-ug-user-income");

        UserIncome income = UserIncome.builder()
                .id("inc-1")
                .userUuid("user-1")
                .tenantId("pg.citya")
                .sourceOfIncome("DOCTOR")
                .annualIncome(new BigDecimal("2500000.00"))
                .identifierType("PAN")
                .identifierValue("ABCDE1234F")
                .build();

        incomeRepository.saveIncome(income);

        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(kafkaProducer).push(eq("save-ug-user-income"), payloadCaptor.capture());

        assertNotNull(payloadCaptor.getValue().get("auditId"));
        assertEquals("inc-1", ((UserIncome) payloadCaptor.getValue().get("Income")).getId());
    }
}
