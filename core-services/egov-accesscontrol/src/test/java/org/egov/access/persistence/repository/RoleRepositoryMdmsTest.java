package org.egov.access.persistence.repository;

import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.model.Role;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RoleRepositoryMdmsTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private RoleRepository roleRepository;

    @Before
    public void setUp() {
        roleRepository = new RoleRepository(namedParameterJdbcTemplate, restTemplate,
                "[?(@.code IN [$code])]",
                "http://mdms/",
                "$.MdmsRes.ACCESSCONTROL-ROLES.roles",
                "ACCESSCONTROL-ROLES",
                "roles");
    }

    @Test
    public void getAllMDMSRolesSplitsStateTenant() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ROLES\":{\"roles\":[{\"code\":\"CITIZEN\",\"name\":\"Citizen\",\"description\":\"d\"}]}}}");

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb.amritsar").codes(List.of("CITIZEN")).build();
        List<Role> roles = roleRepository.getAllMDMSRoles(criteria);
        assertThat(roles).hasSize(1);
    }

    @Test
    public void getAllMDMSRolesParsesResponse() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ROLES\":{\"roles\":[{\"code\":\"CITIZEN\",\"name\":\"Citizen\",\"description\":\"d\"}]}}}");

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb").codes(List.of("CITIZEN")).build();
        List<Role> roles = roleRepository.getAllMDMSRoles(criteria);
        assertThat(roles).hasSize(1);
        assertThat(roles.get(0).getCode()).isEqualTo("CITIZEN");
    }
}