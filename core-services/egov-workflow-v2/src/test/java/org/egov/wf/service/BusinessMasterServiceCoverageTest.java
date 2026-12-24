package org.egov.wf.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.producer.Producer;
import org.egov.wf.repository.BusinessServiceRepository;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.BusinessServiceRequest;
import org.egov.wf.web.models.BusinessServiceSearchCriteria;
import org.egov.wf.web.models.ProcessInstanceSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

@ExtendWith(MockitoExtension.class)
class BusinessMasterServiceCoverageTest {

    @Mock
    private Producer producer;
    @Mock
    private WorkflowConfig config;
    @Mock
    private EnrichmentService enrichmentService;
    @Mock
    private BusinessServiceRepository repository;
    @Mock
    private MDMSService mdmsService;
    @Mock
    private CacheManager cacheManager;

    private BusinessMasterService service;

    @BeforeEach
    void setUp() {
        service = new BusinessMasterService(producer, config, enrichmentService, repository, mdmsService, cacheManager);
    }

    @Test
    void createUpdateSearchAndMaxSla() {
        when(config.getSaveBusinessServiceTopic()).thenReturn("save");
        when(config.getUpdateBusinessServiceTopic()).thenReturn("update");
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(eq("businessService"))).thenReturn(cache);
        when(cacheManager.getCache(eq("roleTenantAndStatusesMapping"))).thenReturn(null);

        BusinessServiceRequest request = new BusinessServiceRequest();
        BusinessService bs = BusinessService.builder().tenantId("pb").businessService("TL").businessServiceSla(10L)
                .build();
        request.setBusinessServices(List.of(bs));

        assertThat(service.create(request)).containsExactly(bs);
        verify(producer).push("save", request);

        when(repository.getBusinessServices(any())).thenReturn(List.of(bs));
        BusinessServiceSearchCriteria criteria = new BusinessServiceSearchCriteria();
        criteria.setTenantId("pb");
        assertThat(service.search(criteria)).containsExactly(bs);

        assertThat(service.update(request)).containsExactly(bs);

        ProcessInstanceSearchCriteria piCriteria = new ProcessInstanceSearchCriteria();
        piCriteria.setTenantId("pb");
        piCriteria.setBusinessService("TL");
        assertThat(service.getMaxBusinessServiceSla(piCriteria)).isEqualTo(10L);
    }
}
