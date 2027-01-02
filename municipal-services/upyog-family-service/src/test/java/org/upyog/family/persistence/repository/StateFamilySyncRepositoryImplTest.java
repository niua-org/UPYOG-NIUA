package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.upyog.family.web.contract.state.StateFamily;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StateFamilySyncRepositoryImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private ObjectMapper objectMapper;
    private StateFamilySyncRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        repository = new StateFamilySyncRepositoryImpl(jdbcTemplate, objectMapper);
    }

    @Test
    @DisplayName("save stages family in cache and persists JSON payload to database")
    void save_PersistsToCacheAndDatabase() throws Exception {
        StateFamily stateFamily = StateFamily.builder()
                .stateCode("PB")
                .stateFamilyId("SF-001")
                .tenantId("pb.amritsar")
                .familyName("Test Family")
                .build();

        repository.save("ref-1", stateFamily);

        assertEquals(stateFamily, repository.findByReferenceId("ref-1"));
        assertEquals(stateFamily, repository.findByStateFamilyId("SF-001"));

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(any(String.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals("ref-1", args[0]);
        assertEquals("PB", args[1]);
        assertEquals("SF-001", args[2]);
        assertNotNull(args[6]);
    }

    @Test
    @DisplayName("findByReferenceId returns null for blank reference id")
    void findByReferenceId_Blank_ReturnsNull() {
        assertNull(repository.findByReferenceId(null));
        assertNull(repository.findByReferenceId("  "));
    }

    @Test
    @DisplayName("findByReferenceId loads from database when cache misses")
    void findByReferenceId_DatabaseFallback() throws Exception {
        StateFamily stored = StateFamily.builder()
                .stateFamilyId("SF-DB")
                .familyName("From DB")
                .build();
        String json = objectMapper.writeValueAsString(stored);

        when(jdbcTemplate.queryForObject(any(String.class), eq(String.class), eq("ref-db")))
                .thenReturn(json);

        StateFamily loaded = repository.findByReferenceId("ref-db");

        assertNotNull(loaded);
        assertEquals("SF-DB", loaded.getStateFamilyId());
        assertEquals("From DB", loaded.getFamilyName());
        assertEquals(loaded, repository.findByReferenceId("ref-db"));
    }

    @Test
    @DisplayName("findByStateFamilyId returns null when unknown")
    void findByStateFamilyId_Unknown_ReturnsNull() {
        when(jdbcTemplate.queryForObject(any(String.class), eq(String.class), eq("missing")))
                .thenThrow(new RuntimeException("not found"));
        assertNull(repository.findByStateFamilyId("missing"));
        assertNull(repository.findByStateFamilyId("  "));
    }
}