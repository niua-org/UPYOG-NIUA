package org.egov.infra.indexer.custom.pgr;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.indexer.util.IndexerConstants;
import org.egov.infra.indexer.util.IndexerUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PGRCustomDecoratorTest {

    @Mock
    private IndexerUtils indexerUtils;

    @Mock
    private RestTemplate restTemplate;

    private PGRCustomDecorator decorator;

    @BeforeEach
    void setUp() throws Exception {
        decorator = new PGRCustomDecorator(indexerUtils, restTemplate);
        setField(decorator, "mdmsHost", "http://mdms/");
        setField(decorator, "mdmsEndpoint", "/mdms-v2/v1/_search");
        setField(decorator, "stateLevelTenantId", "pg");
    }

    @Test
    void enrichDepartmentPlaceholder_appendsDepartmentTokens() {
        String enriched = decorator.enrichDepartmentPlaceholderInPgrRequest("{\"service\":{\"serviceCode\":\"PGR\"}}");

        assertThat(enriched).contains(IndexerConstants.DEPARTMENT_PLACEHOLDER);
        assertThat(enriched).contains(IndexerConstants.DEPT_CODE_PLACEHOLDER);
    }

    @Test
    void getDepartmentCodeForPgrRequest_readsMdms() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", Map.of("RAINMAKER-PGR", Map.of("ServiceDefs", List.of("DEPT-1")))));

        assertThat(decorator.getDepartmentCodeForPgrRequest("{\"service\":{\"serviceCode\":\"PGR\"}}"))
                .isEqualTo("DEPT-1");
    }

    @Test
    void getDepartment_returnsNullOnFailure() {
        Service service = new Service();
        service.setServiceCode("PGR");
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("mdms"));

        assertThat(decorator.getDepartment(service)).isNull();
    }

    @Test
    void dataTransformationForPGR_populatesAssigneeFromGroAction() {
        when(indexerUtils.getObjectMapper()).thenReturn(new ObjectMapper());
        when(indexerUtils.splitCamelCase(anyString())).thenReturn("Pgr Service");
        Service service = new Service();
        service.setServiceCode("PGR");
        ActionInfo gro = new ActionInfo();
        gro.setBy("Grievance Routing Officer:GO-1");
        gro.setAssignee("EMP-9");
        ActionInfo employee = new ActionInfo();
        employee.setBy("Employee:EMP-2");
        ActionHistory history = new ActionHistory();
        history.setActions(List.of(gro, employee));
        ServiceResponse response = ServiceResponse.builder()
                .services(List.of(service))
                .actionHistory(List.of(history))
                .build();

        PGRIndexObject indexObject = decorator.dataTransformationForPGR(response);

        assertThat(indexObject.getServiceRequests()).hasSize(1);
        assertThat(indexObject.getServiceRequests().get(0).getGro()).isEqualTo("Grievance Routing Officer");
        assertThat(indexObject.getServiceRequests().get(0).getAssignee()).isEqualTo("EMP-9");
        assertThat(indexObject.getServiceRequests().get(0).getComplaintCategory()).isEqualTo("Pgr Service");
    }

  @Test
    void prepareMdMsRequestForDept_buildsCriteria() {
        StringBuilder uri = new StringBuilder();
        org.egov.mdms.model.MdmsCriteriaReq req =
                decorator.prepareMdMsRequestForDept(uri, "pg", "PGR", new RequestInfo());

        assertThat(uri.toString()).startsWith("http://mdms/");
        assertThat(req.getMdmsCriteria().getModuleDetails()).isNotEmpty();
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}