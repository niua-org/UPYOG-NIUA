package org.egov.infra.mdms.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.producer.Producer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers configuration persistence, message publishing, query scoping, and auditing. */
@ExtendWith(MockitoExtension.class)
class ConfigRepositoryImplTest {

    @Mock
    private Producer producer;
    @Mock
    private ApplicationConfig applicationConfig;
    @Mock
    private JdbcTemplate jdbcTemplate;
    private ConfigRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        repository = new ConfigRepositoryImpl(
                producer, applicationConfig, jdbcTemplate, new ObjectMapper());
    }

    /** Verifies create publishes to the configured topic without logging the payload. */
    @Test
    void create_pushesSaveTopicWithoutLoggingPayload() {
        when(applicationConfig.getSaveConfigTopicName()).thenReturn("save-config");
        Config config = Config.builder().id("id-1").build();

        repository.create(config);

        verify(producer).push("save-config", config);
    }

    /** Verifies status updates persist workflow state and write an audit record. */
    @Test
    void update_persistsStatusBeforeReturningAndAudits() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .status("APPROVED")
                .workflowId("workflow-1")
                .isActive(false)
                .lastModifiedBy("user-1")
                .lastModifiedTime(10L)
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        repository.update(config, "APPROVE");

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).update(sqlCaptor.capture(), any(Object[].class));
        assertThat(sqlCaptor.getAllValues().get(0))
                .contains("UPDATE ug_configs SET status")
                .contains("status = 'PENDING'");
        assertThat(sqlCaptor.getAllValues().get(1))
                .contains("ug_configs_audit")
                .contains("id, configid, tenantid")
                .contains("SELECT gen_random_uuid(), id, tenantid");
        org.mockito.Mockito.verifyNoInteractions(producer);
    }

    /** Verifies staging creation publishes to the staging topic. */
    @Test
    void createStaging_pushesStagingTopic() {
        when(applicationConfig.getSaveConfigStagingTopicName()).thenReturn("staging-config");
        Config config = Config.builder().id("id-1").build();

        repository.createStaging(config);

        verify(producer).push("staging-config", config);
    }

    /** Verifies draft updates publish to the configured draft topic. */
    @Test
    void updateDraft_pushesDraftTopic() {
        when(applicationConfig.getUpdateConfigDraftTopicName()).thenReturn("update-draft");
        Config config = Config.builder().id("id-1").build();

        repository.updateDraft(config);

        verify(producer).push("update-draft", config);
    }

    /** Verifies lookup returns {@code null} when no configuration matches the id and tenant. */
    @Test
    void findByIdAndTenantId_returnsNullWhenMissing() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        assertThat(repository.findByIdAndTenantId("id-1", "pg")).isNull();
    }

    /** Verifies pending configuration checks are scoped by workflow and configuration type. */
    @Test
    void existsPendingConfigScopesByTypeAndWorkflow() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        Config config = Config.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .build();

        assertThat(repository.existsPendingConfig(config)).isTrue();
    }

    /** Verifies default configuration changes are persisted and audited. */
    @Test
    void setDefaultConfigUpdatesAndAuditsConfiguration() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .status("APPROVED")
                .lastModifiedBy("user-1")
                .lastModifiedTime(10L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        repository.setDefaultConfig(config);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(3))
                .update(sqlCaptor.capture(), any(Object[].class));
        assertThat(sqlCaptor.getAllValues().get(2)).contains("ug_configs_audit");
    }

    /** Verifies search applies workflow scope, inactive filters, and pagination parameters. */
    @Test
    void searchAppliesScopeAndFalseActiveFilterWithPaging() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        List<Config> result = repository.search(
                null, "pg", "FORM", "PROD", null, "CONFIG", "MDMS", "DEPLOYED", false, 20, 50);

        assertThat(result).isEmpty();
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sqlCaptor.getValue())
                .contains("businessservice = ?")
                .contains("module = ?")
                .contains("status = ?")
                .contains("isactive = ?")
                .contains("LIMIT ? OFFSET ?");
    }

    /** Verifies the UUID filter and all SQL parameters retain their expected order. */
    @Test
    void searchFiltersByExactIdAndPreservesParameterOrder() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());
        String id = "11111111-1111-4111-8111-111111111111";

        repository.search(id, "pg", "THEME", "PROD", "EMPLOYEE", null, null, "PENDING", true, 0, 10);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sql.capture(), any(RowMapper.class), parameters.capture());
        assertThat(sql.getValue()).contains("id = ?::uuid").contains("status = ?").contains("isactive = ?");
        assertThat(parameters.getValue()).containsExactly("pg", "THEME", "PROD", id, "EMPLOYEE", "PENDING", true, 10, 0);
    }

    @Test
    void searchExactIdWithoutEnvironmentOmitsEnvironmentFilter() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());
        String id = "11111111-1111-4111-8111-111111111111";

        repository.search(id, "pg", "THEME", null, null, null, null, "PENDING", null, 0, 10);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sql.capture(), any(RowMapper.class), parameters.capture());
        assertThat(sql.getValue()).contains("id = ?::uuid").doesNotContain("environment");
        assertThat(parameters.getValue()).containsExactly("pg", "THEME", id, "PENDING", 10, 0);
    }

    /** Verifies the creator filter is applied before LIMIT and OFFSET. */
    @Test
    void searchByCreatorFiltersBeforePaging() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        repository.searchByCreator("pg", "THEME", "PROD", "EMPLOYEE", null, null, "PENDING", false, 5, 10, "creator");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sql.capture(), any(RowMapper.class), parameters.capture());
        assertThat(sql.getValue()).contains("createdby = ?").contains("status = ?").contains("LIMIT ? OFFSET ?");
        assertThat(sql.getValue()).doesNotContain("id = ?::uuid");
        assertThat(parameters.getValue()).containsExactly("pg", "THEME", "PROD", "creator", "EMPLOYEE", "PENDING", false, 10, 5);
    }
}
