package org.egov.access.persistence.repository;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.web.client.RestTemplate;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.slf4j.LoggerFactory;
import org.egov.access.web.contract.role.RoleRequest;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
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
        when(sqlRowSet.getString(1)).thenReturn(null);

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void checkRoleNameDuplicationWhenCodePresent() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(true);
        when(sqlRowSet.getString(1)).thenReturn("CITIZEN");

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isTrue();
    }

    @Test
    public void checkRoleNameDuplicationWhenCodeMissing() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(true);
        when(sqlRowSet.getString(1)).thenReturn("");

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void checkRoleNameDuplicationWhenRowSetNull() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(null);
        assertThatThrownBy(() -> roleRepository.checkRoleNameDuplicationValidationErrors("Citizen"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    public void checkRoleNameDuplicationWhenNoRow() {
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(false);

        assertThat(roleRepository.checkRoleNameDuplicationValidationErrors("Citizen")).isFalse();
    }

    @Test
    public void createRoleLoggingHandlesNullRoles() {
        RoleRequest roleRequest = new RoleRequest();
        RequestInfo requestInfo = new RequestInfo();
        User user = new User();
        user.setId(1);
        requestInfo.setUserInfo(user);
        roleRequest.setRequestInfo(requestInfo);
        roleRequest.setRoles(null);
        assertThatThrownBy(() -> roleRepository.createRole(roleRequest)).isInstanceOf(NullPointerException.class);
    }

    @Test
    public void createRoleLoggingSkipsWhenInfoDisabled() {
        Logger logger = (Logger) LoggerFactory.getLogger(RoleRepository.class);
        Level previous = logger.getLevel();
        logger.setLevel(Level.OFF);
        try {
            RoleRequest roleRequest = new RoleRequest();
            RequestInfo requestInfo = new RequestInfo();
            User user = new User();
            user.setId(1);
            requestInfo.setUserInfo(user);
            roleRequest.setRequestInfo(requestInfo);
            roleRequest.setRoles(java.util.Collections.emptyList());
            lenient().when(namedParameterJdbcTemplate.batchUpdate(anyString(), any(SqlParameterSource[].class)))
                    .thenReturn(new int[0]);
            assertThat(roleRepository.createRole(roleRequest)).isEmpty();
        } finally {
            logger.setLevel(previous);
        }
    }

    @Test
    public void updateRoleLoggingHandlesNullRoles() {
        RoleRequest roleRequest = new RoleRequest();
        RequestInfo requestInfo = new RequestInfo();
        User user = new User();
        user.setId(1);
        requestInfo.setUserInfo(user);
        roleRequest.setRequestInfo(requestInfo);
        roleRequest.setRoles(null);
        assertThatThrownBy(() -> roleRepository.updateRole(roleRequest)).isInstanceOf(NullPointerException.class);
    }

    @Test
    public void updateRoleLoggingSkipsWhenInfoDisabled() {
        Logger logger = (Logger) LoggerFactory.getLogger(RoleRepository.class);
        Level previous = logger.getLevel();
        logger.setLevel(Level.OFF);
        try {
            RoleRequest roleRequest = new RoleRequest();
            RequestInfo requestInfo = new RequestInfo();
            User user = new User();
            user.setId(1);
            requestInfo.setUserInfo(user);
            roleRequest.setRequestInfo(requestInfo);
            roleRequest.setRoles(java.util.Collections.emptyList());
            lenient().when(namedParameterJdbcTemplate.batchUpdate(anyString(), any(SqlParameterSource[].class)))
                    .thenReturn(new int[0]);
            assertThat(roleRepository.updateRole(roleRequest)).isEmpty();
        } finally {
            logger.setLevel(previous);
        }
    }
}