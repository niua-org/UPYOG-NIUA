package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.Role;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RoleActionRepositoryJdbcTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private SqlRowSet sqlRowSet;

    private RoleActionRepository repository;

    @Before
    public void setUp() {
        repository = new RoleActionRepository(namedParameterJdbcTemplate);
    }

    @Test
    public void uniqueValidationReturnsTrueWhenNoActionsResolved() {
        RoleActionsRequest request = new RoleActionsRequest();
        request.setRole(Role.builder().code("CITIZEN").build());
        request.setTenantId("pb");
        request.setActions(List.of(Action.builder().name("missing").build()));

        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenReturn(sqlRowSet);
        when(sqlRowSet.next()).thenReturn(false);

        assertThat(repository.addUniqueValidationForTenantAndRoleAndAction(request)).isTrue();
    }

    @Test
    public void uniqueValidationTreatsNullRoleCodeAsAvailable() {
        RoleActionsRequest request = new RoleActionsRequest();
        request.setRole(Role.builder().code("CITIZEN").build());
        request.setTenantId("pb");
        request.setActions(List.of(Action.builder().name("a").build()));

        SqlRowSet actionIds = org.mockito.Mockito.mock(SqlRowSet.class);
        SqlRowSet duplicateCheck = org.mockito.Mockito.mock(SqlRowSet.class);
        AtomicInteger calls = new AtomicInteger();
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                when(actionIds.next()).thenReturn(true, false);
                when(actionIds.getInt("id")).thenReturn(1);
                return actionIds;
            }
            when(duplicateCheck.next()).thenReturn(true);
            when(duplicateCheck.getString("rolecode")).thenReturn(null);
            return duplicateCheck;
        });

        assertThat(repository.addUniqueValidationForTenantAndRoleAndAction(request)).isTrue();
    }

    @Test
    public void uniqueValidationTreatsBlankRoleCodeAsAvailable() {
        RoleActionsRequest request = new RoleActionsRequest();
        request.setRole(Role.builder().code("CITIZEN").build());
        request.setTenantId("pb");
        request.setActions(List.of(Action.builder().name("a").build()));

        SqlRowSet actionIds = org.mockito.Mockito.mock(SqlRowSet.class);
        SqlRowSet duplicateCheck = org.mockito.Mockito.mock(SqlRowSet.class);
        AtomicInteger calls = new AtomicInteger();
        when(namedParameterJdbcTemplate.queryForRowSet(anyString(), anyMap())).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                when(actionIds.next()).thenReturn(true, false);
                when(actionIds.getInt("id")).thenReturn(1);
                return actionIds;
            }
            when(duplicateCheck.next()).thenReturn(true);
            when(duplicateCheck.getString("rolecode")).thenReturn("");
            return duplicateCheck;
        });

        assertThat(repository.addUniqueValidationForTenantAndRoleAndAction(request)).isTrue();
    }

}