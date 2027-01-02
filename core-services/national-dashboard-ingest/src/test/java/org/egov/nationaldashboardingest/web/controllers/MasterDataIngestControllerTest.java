package org.egov.nationaldashboardingest.web.controllers;

import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MasterDataIngestControllerTest {

    @Mock
    private IngestService ingestService;

    @InjectMocks
    private MasterDataIngestController controller;

    @Test
    void ingestsMasterData() {
        var response = controller.create(NationalDashboardTestFixtures.masterDataRequest());
        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(ingestService).ingestMasterData(any());
    }
}