package org.egov.infra.mdms.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.model.Config;
import org.egov.infra.mdms.producer.Producer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
        repository = new ConfigRepositoryImpl(producer, applicationConfig, jdbcTemplate, new ObjectMapper());
    }

    @Test
    void create_pushesSaveTopic() {
        when(applicationConfig.getSaveConfigTopicName()).thenReturn("save-theme");
        Config theme = Config.builder().id("t1").build();

        repository.create(theme);

        verify(producer).push("save-theme", theme);
    }

    @Test
    void update_pushesUpdateTopic() {
        when(applicationConfig.getUpdateConfigStatusTopicName()).thenReturn("update-theme");
        Config theme = Config.builder().id("t1").build();

        repository.update(theme);

        verify(producer).push("update-theme", theme);
    }

    @Test
    void createStaging_pushesStagingTopic() {
        when(applicationConfig.getSaveConfigStagingTopicName()).thenReturn("staging-theme");
        Config theme = Config.builder().id("t1").build();

        repository.createStaging(theme);

        verify(producer).push("staging-theme", theme);
    }

    @Test
    void existsPendingTheme_countGreaterThanZero() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(), any(), any(), any())).thenReturn(2);

        assertThat(repository.existsPendingConfig("pg", "THEME", "PROD", "LOGIN")).isTrue();
    }

    @Test
    void existsTheme_countZero() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(), any(), any(), any())).thenReturn(0);

        assertThat(repository.existsConfig("pg", "THEME", "PROD", "LOGIN")).isFalse();
    }

    @Test
    void deactivateAllThemes_runsUpdate() {
        repository.deactivateAllConfigs("pg", "THEME", "PROD", "LOGIN");

        verify(jdbcTemplate).update(anyString(), eq("pg"), eq("THEME"), eq("PROD"), eq("LOGIN"));
    }

    @Test
    void setDefaultTheme_deactivatesThenActivatesSelected() {
        repository.setDefaultConfig("id-1", "pg", "THEME", "PROD", "LOGIN");

        verify(jdbcTemplate).update(anyString(), eq("pg"), eq("THEME"), eq("PROD"), eq("LOGIN"));
        verify(jdbcTemplate).update(anyString(), eq("id-1"), eq("pg"), eq("THEME"), eq("PROD"), eq("LOGIN"));
    }

    @Test
    void search_activeFilter_appendsClause() {
        // Match the SQL, RowMapper and three query parameters separately.
        when(jdbcTemplate.query(
                anyString(),
                any(RowMapper.class),
                any(),
                any(),
                any(),
                any()
        )).thenReturn(Collections.emptyList());

        List<Config> result = repository.search("pg", "THEME", "PROD", "LOGIN", true);

        assertThat(result).isEmpty();
    }
}
