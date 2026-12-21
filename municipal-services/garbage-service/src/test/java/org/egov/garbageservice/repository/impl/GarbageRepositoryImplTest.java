// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.repository.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.kafka.Producer;
import org.egov.garbageservice.repository.builder.GarbageQueryBuilder;
import org.egov.garbageservice.repository.rowmapper.GarbageRowMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class GarbageRepositoryImplTest {

    @Mock
    private Producer producer;

    @Mock
    private GarbageQueryBuilder queryBuilder;

    @Mock
    private GarbageRowMapper rowMapper;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private GarbageServiceConfig config;

    @Test
    void subject_whenConstructed_isNotNull() {
        GarbageRepositoryImpl subject = new GarbageRepositoryImpl(
                producer, queryBuilder, rowMapper, jdbcTemplate, config, new ObjectMapper());
        assertThat(subject).isNotNull();
    }
}
