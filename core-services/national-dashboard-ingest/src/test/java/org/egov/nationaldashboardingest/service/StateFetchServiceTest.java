package org.egov.nationaldashboardingest.service;

import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StateFetchServiceTest {

    @Mock
    private IngestValidator ingestValidator;

    @InjectMocks
    private StateFetchService stateFetchService;

    @Test
    void delegatesToValidator() {
        when(ingestValidator.stateListMDMS(null)).thenReturn(Map.of());
        assertEquals(0, stateFetchService.stateList(null).size());
    }
}