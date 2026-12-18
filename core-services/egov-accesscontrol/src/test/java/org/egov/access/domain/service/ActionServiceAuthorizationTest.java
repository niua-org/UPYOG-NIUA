package org.egov.access.domain.service;

import org.egov.access.domain.model.ActionContainer;
import org.egov.access.domain.model.authorize.AuthorizationRequest;
import org.egov.access.domain.model.authorize.Role;
import org.egov.access.persistence.repository.ActionRepository;
import org.egov.access.persistence.repository.BaseRepository;
import org.egov.access.persistence.repository.MdmsRepository;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionServiceAuthorizationTest {

    @Mock
    private BaseRepository repository;
    @Mock
    private ActionRepository actionRepository;
    @Mock
    private MdmsRepository mdmsRepository;

    private ActionService actionService;

    @Before
    public void before() {
        actionService = new ActionService(repository, actionRepository, mdmsRepository);
    }

    @Test
    public void isAuthorizedMatchesExactUri() {
        ActionContainer citizen = new ActionContainer();
        citizen.getUris().add("/pgr/receivingmode");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("CITIZEN", citizen));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("CITIZEN", "pb.amritsar"), "/pgr/receivingmode", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isTrue();
    }

    @Test
    public void isAuthorizedMatchesRegexUri() {
        ActionContainer citizen = new ActionContainer();
        citizen.getRegexUris().add("/pgr/{id}");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("CITIZEN", citizen));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("CITIZEN", "pb"), "/pgr/42", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isTrue();
    }

    @Test
    public void isAuthorizedChecksMultipleRegexCandidates() {
        ActionContainer citizen = new ActionContainer();
        citizen.getRegexUris().add("/nope/{id}");
        citizen.getRegexUris().add("/yes/{id}");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("CITIZEN", citizen));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("CITIZEN", "pb.amritsar"), "/yes/7", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isTrue();
    }

    @Test
    public void isAuthorizedUsesRequestTenantMembership() {
        ActionContainer employee = new ActionContainer();
        employee.getUris().add("/local");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("EMPLOYEE", employee));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("EMPLOYEE", "pb.amritsar"), "/local", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isTrue();
    }

    @Test
    public void isAuthorizedUsesStateLevelTenantForRoleMatch() {
        ActionContainer employee = new ActionContainer();
        employee.getUris().add("/hr/leave");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("EMPLOYEE", employee));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("EMPLOYEE", "pb"), "/hr/leave", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isTrue();
    }

    @Test
    public void ignoresRolesOutsideTenantScope() {
        ActionContainer scoped = new ActionContainer();
        scoped.getUris().add("/only-other");
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of("OTHER", scoped));

        AuthorizationRequest request = new AuthorizationRequest(
                roles("OTHER", "other-state"), "/only-other", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isFalse();
    }

    @Test
    public void isAuthorizedReturnsFalseWhenNoMatch() {
        when(mdmsRepository.fetchRoleActionData("pb")).thenReturn(Map.of());

        AuthorizationRequest request = new AuthorizationRequest(
                roles("CITIZEN", "pb.amritsar"), "/unknown", Set.of("pb.amritsar"));

        assertThat(actionService.isAuthorized(request)).isFalse();
    }

    private static Set<Role> roles(String code, String tenantId) {
        Set<Role> roles = new HashSet<>();
        Role role = new Role();
        role.setCode(code);
        role.setTenantId(tenantId);
        roles.add(role);
        return roles;
    }
}