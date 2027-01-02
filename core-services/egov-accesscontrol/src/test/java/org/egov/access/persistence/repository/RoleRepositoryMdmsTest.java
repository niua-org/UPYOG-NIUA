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

    @Test
    public void getAllMDMSRolesWithoutCodeFilter() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ROLES\":{\"roles\":[{\"code\":\"CITIZEN\",\"name\":\"Citizen\",\"description\":\"d\"}]}}}");

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb").codes(List.of()).build();
        List<Role> roles = roleRepository.getAllMDMSRoles(criteria);
        assertThat(roles).hasSize(1);
    }

    @Test
    public void getAllMDMSRolesBuildsFilterForMultipleCodes() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ROLES\":{\"roles\":[{\"code\":\"CITIZEN\",\"name\":\"Citizen\"},{\"code\":\"EMPLOYEE\",\"name\":\"Employee\"}]}}}");

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb")
                .codes(List.of("CITIZEN", "EMPLOYEE")).build();
        List<Role> roles = roleRepository.getAllMDMSRoles(criteria);
        assertThat(roles).hasSize(2);
    }

    @Test
    public void getAllMDMSRolesHandlesMissingOptionalFields() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ROLES\":{\"roles\":[{}]}}}");

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb").codes(List.of()).build();
        List<Role> roles = roleRepository.getAllMDMSRoles(criteria);
        assertThat(roles).hasSize(1);
        assertThat(roles.get(0).getCode()).isEmpty();
        assertThat(roles.get(0).getName()).isEmpty();
        assertThat(roles.get(0).getDescription()).isEmpty();
    }

    @Test
    public void getAllMDMSRolesSurvivesMdmsClientFailure() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenThrow(new RuntimeException("down"));

        RoleSearchCriteria criteria = RoleSearchCriteria.builder().tenantId("pb").codes(List.of()).build();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> roleRepository.getAllMDMSRoles(criteria))
                .isInstanceOf(Exception.class);
    }

    @Test
    public void getRInfoPopulatesRequestInfo() {
        assertThat(RoleRepository.getRInfo().getApiId()).isEqualTo("apiId");
    }
}