package org.egov.nationaldashboardingest.repository;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.web.models.BulkIngestJob;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BulkIngestJobRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private Producer producer;
    @Mock
    private ApplicationProperties applicationProperties;

    @InjectMocks
    private BulkIngestJobRepository repository;

    @Test
    void findSaveAndUpdate() {
        BulkIngestJob job = BulkIngestJob.builder().id("1").fileName("f").status("IN_PROGRESS").build();
        when(jdbcTemplate.queryForObject(anyString(), any(BeanPropertyRowMapper.class), anyString())).thenReturn(job);
        assertTrue(repository.findByFileName("f").isPresent());

        when(jdbcTemplate.queryForObject(anyString(), any(BeanPropertyRowMapper.class), anyString()))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertTrue(repository.findByFileName("missing").isEmpty());

        when(applicationProperties.getSaveBulkIngestJobTopic()).thenReturn("save");
        repository.save(job);
        verify(producer).push(eq("save"), any());

        when(applicationProperties.getUpdateBulkIngestJobTopic()).thenReturn("update");
        repository.updateJobStatus("1", "COMPLETED", 1, 0, 1L);
        verify(producer).push(eq("update"), any());

        repository.save(null);

        when(jdbcTemplate.queryForObject(anyString(), any(BeanPropertyRowMapper.class), anyString()))
                .thenThrow(new RuntimeException("db"));
        assertTrue(repository.findByFileName("err").isEmpty());
    }
}