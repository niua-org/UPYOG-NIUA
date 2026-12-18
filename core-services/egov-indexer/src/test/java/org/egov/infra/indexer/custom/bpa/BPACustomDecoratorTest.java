package org.egov.infra.indexer.custom.bpa;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.indexer.custom.bpa.landInfo.LandInfo;
import org.egov.infra.indexer.custom.bpa.landInfo.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BPACustomDecoratorTest {

    @Mock
    private RestTemplate restTemplate;

    private ObjectMapper mapper;
    private BPACustomDecorator decorator;

    @BeforeEach
    void setUp() throws Exception {
        mapper = new ObjectMapper();
        decorator = spy(new BPACustomDecorator(restTemplate, mapper));
        setField(decorator, "mdmsHost", "http://mdms/");
        setField(decorator, "mdmsEndpoint", "/mdms-v2/v1/_search");
        setField(decorator, "edcrHost", "http://edcr/");
        setField(decorator, "getPlanEndPoint", "/edcr/plan");
        setField(decorator, "bpaHost", "http://bpa/");
        setField(decorator, "bpaEndpoint", "/bpa/_search");
    }

    @Test
    void transformData_enrichesLandAndUnits() {
        BPARequest request = sampleRequest("INPROGRESS");
        BPA searched = sampleBpaWithLand();
        doReturn(searched).when(decorator).bpaSearch(any(), any());
        doReturn(250).when(decorator).getPlotAreafromEdcr(any(), any(), any());
        doReturn(Set.of("Residential")).when(decorator).fetchOccupancyNames(any(), any(), any());

        EnrichedBPARequest enriched = decorator.transformData(request);

        assertThat(enriched.getBPA().getLandInfo().getPlotArea()).isEqualTo(250);
        assertThat(enriched.getBPA().getLandInfo().getUnit()).hasSize(1);
        assertThat(enriched.getBPA().getLandInfo().getUnit().get(0).getOccupancyType())
                .containsExactly("Residential");
    }

    @Test
    void transformData_approvedStatus_fetchesApprovedPlotArea() {
        BPARequest request = sampleRequest("APPROVED");
        BPA searched = sampleBpaWithLand();
        doReturn(searched).when(decorator).bpaSearch(any(), any());
        doReturn("EDCR-9").when(decorator).fetchPermitNumber(any(), any());
        doReturn(99.5d).when(decorator).getEDCRDetails(any(), any(), any());
        doReturn(250).when(decorator).getPlotAreafromEdcr(any(), any(), any());
        doReturn(Set.of("Residential")).when(decorator).fetchOccupancyNames(any(), any(), any());

        EnrichedBPARequest enriched = decorator.transformData(request);

        assertThat(enriched.getBPA().getLandInfo().getPlotAreaApproved()).isEqualTo(99.5d);
    }

    @Test
    void fetchResult_httpClientError_throwsServiceCallException() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "bad", null, null, null));

        assertThatThrownBy(() -> decorator.fetchResult(new StringBuilder("http://x"), new RequestInfoWrapper()))
                .isInstanceOf(org.egov.tracer.model.ServiceCallException.class);
    }

    @Test
    void fetchResult_genericFailure_throwsServiceCallException() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("down"));

        assertThatThrownBy(() -> decorator.fetchResult(new StringBuilder("http://x"), new RequestInfoWrapper()))
                .isInstanceOf(org.egov.tracer.model.ServiceCallException.class);
    }

    @Test
    void fetchOccupancyNames_emptyTenant_returnsInputSet() {
        Set<String> input = Set.of("A1");
        assertThat(decorator.fetchOccupancyNames(new RequestInfo(), "", input)).isEqualTo(input);
    }

    @Test
    void fetchOccupancyCode_emptyTenant_returnsEmpty() {
        assertThat(decorator.fetchOccupancyCode(new RequestInfo(), "", new String[] {"A"})).isEmpty();
    }

    @Test
    void bpaSearch_emptyResponse_returnsNull() {
        doReturn(null).when(decorator).fetchResult(any(), any());
        assertThat(decorator.bpaSearch(new RequestInfo(), new BPA())).isNull();
    }

    @Test
    void getPlotAreafromEdcr_emptyResponse_returnsNull() {
        doReturn(new LinkedHashMap<>()).when(decorator).fetchResult(any(), any());

        assertThat(decorator.getPlotAreafromEdcr("EDCR", new RequestInfo(), sampleBpaWithLand())).isNull();
    }

    private static BPARequest sampleRequest(String status) {
        return BPARequest.builder()
                .requestInfo(new RequestInfo())
                .bpa(BPA.builder()
                        .status(status)
                        .tenantId("pg.citya")
                        .applicationNo("APP-1")
                        .edcrNumber("EDCR-1")
                        .build())
                .build();
    }

    private static BPA sampleBpaWithLand() {
        Unit unit = Unit.builder()
                .id("u1")
                .tenantId("pg.citya")
                .occupancyType("RES")
                .usageCategory("CAT")
                .build();
        LandInfo land = LandInfo.builder()
                .id("land-1")
                .tenantId("pg.citya")
                .unit(new ArrayList<>(List.of(unit)))
                .build();
        return BPA.builder()
                .tenantId("pg.citya")
                .applicationNo("APP-1")
                .approvalNo("APR-1")
                .landInfo(land)
                .build();
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}