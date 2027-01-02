package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.databind.node.TextNode;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.models.IngestAckData;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngestServiceTest {

    @Mock
    private CustomIndexRequestDecorator decorator;
    @Mock
    private ElasticSearchRepository repository;
    @Mock
    private ApplicationProperties applicationProperties;
    @Mock
    private IngestValidator ingestValidator;
    @Mock
    private Producer producer;

    @InjectMocks
    private IngestService ingestService;

    @Test
    void ingestData_superUserPath() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        when(applicationProperties.getNationalDashboardUser()).thenReturn(props.getNationalDashboardUser());
        when(applicationProperties.getModuleIndexMapping()).thenReturn(props.getModuleIndexMapping());
        when(applicationProperties.getKeyDataTopic()).thenReturn("key-topic");

        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("super-uuid", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();

        when(ingestValidator.verifyPropertyType(any())).thenReturn(Set.of("Digital"));
        when(ingestValidator.verifyPaymentChannel(any())).thenReturn(Set.of("Digital"));
        when(ingestValidator.verifyIfDataAlreadyIngested(any())).thenReturn(new IngestAckData());
        when(ingestValidator.verifyUsage(any(), any())).thenReturn(true);
        when(ingestValidator.verifyPayment(any(), any())).thenReturn(true);
        when(decorator.createFlattenedIndexRequest(any())).thenReturn(List.of(new TextNode("doc")));

        assertEquals(1, ingestService.ingestData(request).size());
        verify(repository).pushDataToKafkaConnector(anyMap());
        verify(producer).push(eq("key-topic"), any());
    }

    @Test
    void ingestData_rejectsInvalidTenant() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        when(applicationProperties.getNationalDashboardUser()).thenReturn(props.getNationalDashboardUser());
        when(ingestValidator.verifyTenant(any(), any())).thenReturn(false);

        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("state-uuid", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();
        assertThrows(CustomException.class, () -> ingestService.ingestData(request));
    }

    @Test
    void ingestData_commonModuleAndValidationFailures() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        when(applicationProperties.getNationalDashboardUser()).thenReturn(props.getNationalDashboardUser());
        when(applicationProperties.getModuleIndexMapping()).thenReturn(props.getModuleIndexMapping());
        when(applicationProperties.getKeyDataTopic()).thenReturn("key-topic");

        var commonData = NationalDashboardTestFixtures.sampleMetricData();
        commonData.setModule("COMMON");
        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("super-uuid", "pb.amritsar"))
                .ingestData(List.of(commonData))
                .build();

        when(ingestValidator.verifyPropertyType(any())).thenReturn(Set.of());
        when(ingestValidator.verifyPaymentChannel(any())).thenReturn(Set.of());
        when(ingestValidator.verifyIfDataAlreadyIngested(any())).thenReturn(new IngestAckData());
        when(ingestValidator.verifyUsage(any(), any())).thenReturn(true);
        when(ingestValidator.verifyPayment(any(), any())).thenReturn(true);
        when(decorator.createFlattenedIndexRequestForCommon(any())).thenReturn(List.of(new TextNode("c")));

        ingestService.ingestData(request);
        verify(decorator).createFlattenedIndexRequestForCommon(any());

        when(ingestValidator.verifyUsage(any(), any())).thenReturn(false);
        assertThrows(CustomException.class, () -> ingestService.ingestData(request));
        when(ingestValidator.verifyUsage(any(), any())).thenReturn(true);
        when(ingestValidator.verifyPayment(any(), any())).thenReturn(false);
        assertThrows(CustomException.class, () -> ingestService.ingestData(request));
    }

    @Test
    void ingestMasterData_indexesToEs() {
        when(applicationProperties.getMasterDataIndex()).thenReturn("master-index");
        when(decorator.createFlattenedMasterDataRequest(any())).thenReturn(List.of("{\"a\":1}"));

        ingestService.ingestMasterData(NationalDashboardTestFixtures.masterDataRequest());
        verify(repository).indexFlattenedDataToES(anyMap());
        verify(ingestValidator).verifyCrossStateMasterDataRequest(any(MasterDataRequest.class));
    }
}