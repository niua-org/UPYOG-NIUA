package org.egov.infra.indexer.custom.pt;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PTCustomDecoratorTest {

    @Mock
    private RestTemplate restTemplate;

    private PTCustomDecorator decorator;

    @BeforeEach
    void setUp() throws Exception {
        decorator = new PTCustomDecorator(restTemplate);
        setField(decorator, "ptHost", "http://pt/");
        setField(decorator, "ptSearchEndPoint", "/property/_search");
    }

    @Test
    void transformData_addsConsumerCodes() {
        PropertyDetail detail = new PropertyDetail();
        detail.setAssessmentNumber("ASMT-1");
        Property property = new Property();
        property.setPropertyId("PT-1");
        property.setPropertyDetails(new ArrayList<>(List.of(detail)));

        List<Property> result = decorator.transformData(List.of(property));

        assertThat(result.get(0).getConsumerCodes()).containsExactly("PT-1:ASMT-1");
    }

    @Test
    void dataTransformForPTUpdate_mergesHistoricalAssessments() {
        PropertyRequest request = sampleRequest();
        PropertyResponse response = new PropertyResponse();
        Property historic = new Property();
        PropertyDetail previous = new PropertyDetail();
        previous.setAssessmentNumber("OLD");
        historic.setPropertyDetails(new ArrayList<>(List.of(previous)));
        AuditDetails audit = new AuditDetails();
        audit.setCreatedTime(1L);
        audit.setCreatedBy("creator");
        historic.setAuditDetails(audit);
        response.setProperties(List.of(historic));
        when(restTemplate.postForObject(anyString(), any(), eq(PropertyResponse.class))).thenReturn(response);

        PropertyRequest result = decorator.dataTransformForPTUpdate(request);

        assertThat(result.getProperties().get(0).getPropertyDetails()).hasSize(2);
        assertThat(result.getProperties().get(0).getAuditDetails().getCreatedBy()).isEqualTo("creator");
    }

    @Test
    void dataTransformForPTUpdate_emptySearchResult_returnsNull() {
        PropertyRequest request = sampleRequest();
        PropertyResponse response = new PropertyResponse();
        response.setProperties(List.of());
        when(restTemplate.postForObject(anyString(), any(), eq(PropertyResponse.class))).thenReturn(response);

        assertThat(decorator.dataTransformForPTUpdate(request)).isNull();
    }

    @Test
    void dataTransformForPTUpdate_nullSearchResult_returnsNull() {
        PropertyRequest request = sampleRequest();
        when(restTemplate.postForObject(anyString(), any(), eq(PropertyResponse.class))).thenReturn(null);

        assertThat(decorator.dataTransformForPTUpdate(request)).isNull();
    }

    @Test
    void dataTransformForPTUpdate_remoteFailure_returnsNull() {
        PropertyRequest request = sampleRequest();
        when(restTemplate.postForObject(any(), any(), eq(PropertyResponse.class)))
                .thenThrow(new RuntimeException("pt down"));

        assertThat(decorator.dataTransformForPTUpdate(request)).isNull();
    }

    private static PropertyRequest sampleRequest() {
        Property property = new Property();
        property.setPropertyId("PT-1");
        property.setTenantId("pg.citya");
        property.setPropertyDetails(new ArrayList<>(List.of(new PropertyDetail())));
        property.setAuditDetails(new AuditDetails());
        return PropertyRequest.builder()
                .requestInfo(new RequestInfo())
                .properties(new ArrayList<>(List.of(property)))
                .build();
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}