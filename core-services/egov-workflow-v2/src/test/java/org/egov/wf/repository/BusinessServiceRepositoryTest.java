package org.egov.wf.repository;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.repository.querybuilder.BusinessServiceQueryBuilder;
import org.egov.wf.repository.rowmapper.BusinessServiceRowMapper;
import org.egov.wf.service.MDMSService;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.BusinessServiceSearchCriteria;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

@ContextConfiguration(classes = {BusinessServiceRepository.class})
@ExtendWith(SpringExtension.class)
class BusinessServiceRepositoryTest {
    @MockBean
    private BusinessServiceQueryBuilder businessServiceQueryBuilder;

    @Autowired
    private BusinessServiceRepository businessServiceRepository;

    @MockBean
    private BusinessServiceRowMapper businessServiceRowMapper;

    @MockBean
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private MDMSService mDMSService;

    @MockBean
    private WorkflowConfig workflowConfig;


    @Test
    void testGetBusinessServices() {
        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        assertTrue(this.businessServiceRepository.getBusinessServices(new BusinessServiceSearchCriteria()).isEmpty());
        verify(this.mDMSService).getStateLevelMapping();
    }




    @Test
    void testGetBusinessServiceswithEmpty() throws DataAccessException {
        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder.getBusinessServices((BusinessServiceSearchCriteria) any(),
                (List<Object>) any())).thenReturn("Business Services");

        ArrayList<String> stringList = new ArrayList<>();
        stringList.add("foo");
        ArrayList<String> stateUuids = new ArrayList<>();
        assertTrue(this.businessServiceRepository
                .getBusinessServices(new BusinessServiceSearchCriteria("42", stringList, stateUuids, new ArrayList<>()))
                .isEmpty());
        verify(this.mDMSService).getStateLevelMapping();
        verify(this.jdbcTemplate).query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper));
        verify(this.businessServiceQueryBuilder).getBusinessServices((BusinessServiceSearchCriteria) any(),
                (List<Object>) any());
    }


    @Test

    void testGetBusinessServicesWithnull() throws DataAccessException {

        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder.getBusinessServices((BusinessServiceSearchCriteria) any(),
                (List<Object>) any())).thenReturn("Business Services");

        ArrayList<String> stringList = new ArrayList<>();
        stringList.add("foo");
        ArrayList<String> stateUuids = new ArrayList<>();
        BusinessServiceSearchCriteria criteria = new BusinessServiceSearchCriteria("42.amritsar", stringList,
                stateUuids, new ArrayList<>());
        assertTrue(this.businessServiceRepository.getBusinessServices(criteria).isEmpty());
        verify(this.jdbcTemplate).query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper));
    }


    @Test

    void testGetBusinessServiceswithstring() throws DataAccessException {

        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder.getBusinessServices((BusinessServiceSearchCriteria) any(),
                (List<Object>) any())).thenReturn("Business Services");

        ArrayList<String> stringList = new ArrayList<>();
        stringList.add("foo");
        ArrayList<String> stateUuids = new ArrayList<>();
        BusinessServiceSearchCriteria criteria = new BusinessServiceSearchCriteria("42", stringList, stateUuids,
                new ArrayList<>());
        assertTrue(this.businessServiceRepository.getBusinessServices(criteria).isEmpty());
        verify(this.jdbcTemplate).query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper));
    }


    @Test
    void testGetRoleTenantAndStatusMappingwithlist() throws DataAccessException {
        when(this.workflowConfig.getStateLevelTenantId()).thenReturn("42");
        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder
                .getBusinessServices((org.egov.wf.web.models.BusinessServiceSearchCriteria) any(), (List<Object>) any()))
                .thenReturn("Business Services");
        assertTrue(this.businessServiceRepository.getRoleTenantAndStatusMapping().isEmpty());
        verify(this.mDMSService).getStateLevelMapping();
        verify(this.jdbcTemplate).query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper));
        verify(this.businessServiceQueryBuilder)
                .getBusinessServices((org.egov.wf.web.models.BusinessServiceSearchCriteria) any(), (List<Object>) any());
    }

    @Test

    void testGetRoleTenantAndStatusMappingwithnull() throws DataAccessException {

        when(this.workflowConfig.getStateLevelTenantId()).thenReturn("42");
        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder
                .getBusinessServices((org.egov.wf.web.models.BusinessServiceSearchCriteria) any(), (List<Object>) any()))
                .thenReturn("Business Services");
        assertTrue(this.businessServiceRepository.getRoleTenantAndStatusMapping().isEmpty());
    }


    @Test

    void testGetRoleTenantAndStatusMapping() throws DataAccessException {

        when(this.workflowConfig.getStateLevelTenantId()).thenReturn("42");
        when(this.mDMSService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(this.jdbcTemplate.query(any(String.class), any(Object[].class), eq(this.businessServiceRowMapper)))
                .thenReturn(new ArrayList<>());
        when(this.businessServiceQueryBuilder
                .getBusinessServices((org.egov.wf.web.models.BusinessServiceSearchCriteria) any(), (List<Object>) any()))
                .thenReturn("Business Services");
        assertTrue(this.businessServiceRepository.getRoleTenantAndStatusMapping().isEmpty());
}
}
