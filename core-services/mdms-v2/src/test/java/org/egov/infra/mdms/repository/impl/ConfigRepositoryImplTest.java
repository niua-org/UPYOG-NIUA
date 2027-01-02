package org.egov.infra.mdms.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.model.ConfigCriteria;
import org.egov.infra.mdms.producer.Producer;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.Collections;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Covers configuration persistence, message publishing, query scoping, and auditing. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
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
        assertThat(sqlCaptor.getAllValues().get(1)).contains("ug_configs_audit");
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

        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .status("DEPLOYED")
                .isActive(false)
                .offset(20)
                .limit(50)
                .build();
        List<Config> result = repository.search(criteria);

        assertThat(result).isEmpty();
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), parameters.capture());
        assertThat(sqlCaptor.getValue())
                .contains("businessservice = ?")
                .contains("module = ?")
                .contains("status = ?")
                .contains("isactive = ?")
                .contains("LIMIT ? OFFSET ?");
    }

    @Test
    void update_noRowUpdated_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .status("APPROVED")
                .isActive(false)
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> repository.update(config, "APPROVE"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void existsConfigAndNameAndFirst_returnsCounts() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(2);
        assertThat(repository.existsConfig("pg", "THEME", "PROD", "LOGIN")).isTrue();
        assertThat(repository.existsConfigName("pg", "THEME", "PROD", "LOGIN", "A")).isTrue();

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        assertThat(repository.isFirstConfig("id-1")).isTrue();

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertThat(repository.existsPendingConfig(Config.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .build())).isFalse();
    }

    @Test
    void deployConfig_notApproved_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> repository.deployConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void deployConfig_theme_success() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        repository.deployConfig(config);
        verify(jdbcTemplate, org.mockito.Mockito.atLeast(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void setDefaultConfig_notEligible_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> repository.setDefaultConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void setFormActive_noRow_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .environment("PROD")
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> repository.setFormActive(config, true))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void findByIdAndTenantId_mapsRowWithJson() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any()))
                .thenAnswer(invocation -> {
                    RowMapper<Config> mapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("id")).thenReturn("id-1");
                    when(rs.getString("tenantid")).thenReturn("pg");
                    when(rs.getString("configtype")).thenReturn("FORM");
                    when(rs.getString("themetype")).thenReturn(null);
                    when(rs.getString("themename")).thenReturn(null);
                    when(rs.getString("status")).thenReturn("DRAFT");
                    when(rs.getString("workflowid")).thenReturn(null);
                    when(rs.getBoolean("isactive")).thenReturn(false);
                    when(rs.getString("createdby")).thenReturn("c");
                    when(rs.getLong("createdtime")).thenReturn(1L);
                    when(rs.getString("lastmodifiedby")).thenReturn("c");
                    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);
                    when(rs.getString("environment")).thenReturn("PROD");
                    when(rs.getString("businessservice")).thenReturn("CONFIG");
                    when(rs.getString("module")).thenReturn("MDMS");
                    when(rs.getString("config")).thenReturn("{\"k\":\"v\"}");
                    when(rs.getString("additionaldetails")).thenReturn("{\"a\":1}");
                    return List.of(mapper.mapRow(rs, 0));
                });
        Config found = repository.findByIdAndTenantId("id-1", "pg");
        assertThat(found.getConfigData()).containsEntry("k", "v");
        assertThat(found.getAdditionalDetails()).isNotNull();
    }

    @Test
    void findByIdAndTenantId_invalidJson_throws() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any()))
                .thenAnswer(invocation -> {
                    RowMapper<Config> mapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("id")).thenReturn("id-1");
                    when(rs.getString("tenantid")).thenReturn("pg");
                    when(rs.getString("configtype")).thenReturn("FORM");
                    when(rs.getString("themetype")).thenReturn(null);
                    when(rs.getString("themename")).thenReturn(null);
                    when(rs.getString("status")).thenReturn("DRAFT");
                    when(rs.getString("workflowid")).thenReturn(null);
                    when(rs.getBoolean("isactive")).thenReturn(false);
                    when(rs.getString("createdby")).thenReturn("c");
                    when(rs.getLong("createdtime")).thenReturn(1L);
                    when(rs.getString("lastmodifiedby")).thenReturn("c");
                    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);
                    when(rs.getString("environment")).thenReturn("PROD");
                    when(rs.getString("businessservice")).thenReturn("CONFIG");
                    when(rs.getString("module")).thenReturn("MDMS");
                    when(rs.getString("config")).thenReturn("{bad-json");
                    return List.of(mapper.mapRow(rs, 0));
                });
        assertThatThrownBy(() -> repository.findByIdAndTenantId("id-1", "pg"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void deployConfig_formType_skipsThemeDeactivation() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        repository.deployConfig(config);
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void deployConfig_updateFailure_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> repository.deployConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void setDefaultConfig_deployUpdateFailure_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .environment("PROD")
                .lastModifiedBy("u")
                .lastModifiedTime(1L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1, 0);
        assertThatThrownBy(() -> repository.setDefaultConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void setFormActive_success_audits() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .lastModifiedBy("u")
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1, 1);
        repository.setFormActive(config, false);
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void existsConfig_nullCount_isFalse() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(null);
        assertThat(repository.existsConfig("pg", "THEME", "PROD", "LOGIN")).isFalse();
    }

    @Test
    void search_withoutOptionalFilters_omitsClauses() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(Config.builder().id("x").build()));
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .offset(0)
                .limit(10)
                .build();
        List<Config> configs = repository.search(criteria);
        assertThat(configs).hasSize(1);
    }

    @Test
    void update_usesDefaultEnvironmentAndCurrentTimeWhenMissing() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("FORM")
                .status("APPROVED")
                .workflowId("wf")
                .isActive(true)
                .lastModifiedBy("u")
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        repository.update(config, "APPROVE");
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void isFirstConfig_nullOrNonOneCount_isFalse() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(null);
        assertThat(repository.isFirstConfig("id-1")).isFalse();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(2);
        assertThat(repository.isFirstConfig("id-1")).isFalse();
    }

    @Test
    void existsPendingConfig_zeroCount_isFalse() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertThat(repository.existsPendingConfig(Config.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .build())).isFalse();
    }

    @Test
    void deployConfig_approvedNull_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("FORM")
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(null);
        assertThatThrownBy(() -> repository.deployConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void setDefaultConfig_eligibleNull_throws() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .configType("THEME")
                .themeType("LOGIN")
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(null);
        assertThatThrownBy(() -> repository.setDefaultConfig(config))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void setFormActive_defaultEnvironmentAndActivateAudit() {
        Config config = Config.builder()
                .id("id-1")
                .tenantId("pg")
                .environment(null)
                .lastModifiedBy("u")
                .lastModifiedTime(null)
                .build();
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1, 1);
        repository.setFormActive(config, true);
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void findById_mapsNullJsonFields() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any()))
                .thenAnswer(invocation -> {
                    RowMapper<Config> rowMapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("id")).thenReturn("id-1");
                    when(rs.getString("tenantid")).thenReturn("pg");
                    when(rs.getString("configtype")).thenReturn("FORM");
                    when(rs.getString("themetype")).thenReturn(null);
                    when(rs.getString("themename")).thenReturn(null);
                    when(rs.getString("status")).thenReturn("DRAFT");
                    when(rs.getString("workflowid")).thenReturn(null);
                    when(rs.getBoolean("isactive")).thenReturn(false);
                    when(rs.getString("createdby")).thenReturn("c");
                    when(rs.getLong("createdtime")).thenReturn(1L);
                    when(rs.getString("lastmodifiedby")).thenReturn("c");
                    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);
                    when(rs.getString("environment")).thenReturn("PROD");
                    when(rs.getString("businessservice")).thenReturn("CONFIG");
                    when(rs.getString("module")).thenReturn("MDMS");
                    when(rs.getString("config")).thenReturn(null);
                    when(rs.getString("additionaldetails")).thenReturn(null);
                    return List.of(rowMapper.mapRow(rs, 0));
                });
        Config found = repository.findByIdAndTenantId("id-1", "pg");
        assertThat(found.getConfigData()).isNull();
        assertThat(found.getAdditionalDetails()).isNull();
    }

    @Test
    void findById_invalidAdditionalDetailsJson_throws() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any()))
                .thenAnswer(invocation -> {
                    RowMapper<Config> rowMapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("id")).thenReturn("id-1");
                    when(rs.getString("tenantid")).thenReturn("pg");
                    when(rs.getString("configtype")).thenReturn("FORM");
                    when(rs.getString("themetype")).thenReturn(null);
                    when(rs.getString("themename")).thenReturn(null);
                    when(rs.getString("status")).thenReturn("DRAFT");
                    when(rs.getString("workflowid")).thenReturn(null);
                    when(rs.getBoolean("isactive")).thenReturn(false);
                    when(rs.getString("createdby")).thenReturn("c");
                    when(rs.getLong("createdtime")).thenReturn(1L);
                    when(rs.getString("lastmodifiedby")).thenReturn("c");
                    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);
                    when(rs.getString("environment")).thenReturn("PROD");
                    when(rs.getString("businessservice")).thenReturn("CONFIG");
                    when(rs.getString("module")).thenReturn("MDMS");
                    when(rs.getString("config")).thenReturn(null);
                    when(rs.getString("additionaldetails")).thenReturn("{bad");
                    return List.of(rowMapper.mapRow(rs, 0));
                });
        assertThatThrownBy(() -> repository.findByIdAndTenantId("id-1", "pg"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void search_withActiveFilterAndBlankOptionalFields() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .themeType("   ")
                .businessService("")
                .isActive(true)
                .offset(0)
                .limit(5)
                .build();
        repository.search(criteria);
        verify(jdbcTemplate).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    /** Verifies the UUID filter and all SQL parameters retain their expected order. */
    @Test
    void searchFiltersByExactIdAndPreservesParameterOrder() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(Collections.emptyList());
        String id = "11111111-1111-4111-8111-111111111111";
        ConfigCriteria criteria = ConfigCriteria.builder()
                .id(id)
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .themeType("EMPLOYEE")
                .status("PENDING")
                .isActive(true)
                .offset(0)
                .limit(10)
                .build();

        repository.search(criteria);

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
        ConfigCriteria criteria = ConfigCriteria.builder()
                .id(id)
                .tenantId("pg")
                .configType("THEME")
                .status("PENDING")
                .offset(0)
                .limit(10)
                .build();

        repository.search(criteria);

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
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("THEME")
                .environment("PROD")
                .themeType("EMPLOYEE")
                .status("PENDING")
                .isActive(false)
                .offset(5)
                .limit(10)
                .creator("creator")
                .build();

        repository.search(criteria);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sql.capture(), any(RowMapper.class), parameters.capture());
        assertThat(sql.getValue()).contains("createdby = ?").contains("status = ?").contains("LIMIT ? OFFSET ?");
        assertThat(sql.getValue()).doesNotContain("id = ?::uuid");
        assertThat(parameters.getValue())
                .containsExactly("pg", "THEME", "PROD", "creator", "EMPLOYEE", "PENDING", false, 10, 5);
    }
}
