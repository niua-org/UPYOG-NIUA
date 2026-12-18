package org.egov.access.persistence.repository;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RoleRepositoryJdbcTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private RestTemplate restTemplate;
    @Mock
    private SqlRowSet sqlRowSet;

    private RoleRepository roleRepository;

    @Before
    public void setUp() {
        roleRepository = new RoleRepository(namedParameterJdbcTemplate, restTemplate,
                "[?(@.code IN [$code])]", "http://mdms/", "$.MdmsRes.ACCESSCONTROL-ROLES.roles",
                "ACCESSCONTROL-ROLES", "roles");
    }

    @Test
    public void checkRoleNameDuplicationWhenCodeNull() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(true);
        when(sqlRowSet.getString("code")).thenReturn(null);

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void checkRoleNameDuplicationWhenCodePresent() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(true);
        when(sqlRowSet.getString("code")).thenReturn("CITIZEN");

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isTrue();
    }

    @Test
    public void checkRoleNameDuplicationWhenCodeMissing() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(true);
        when(sqlRowSet.getString("code")).thenReturn("");

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void checkRoleNameDuplicationWhenRowSetNull() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(null);
        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void checkRoleNameDuplicationWhenNoRow() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(false);

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }
}