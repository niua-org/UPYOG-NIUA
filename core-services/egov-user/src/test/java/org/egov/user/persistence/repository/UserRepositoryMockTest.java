package org.egov.user.persistence.repository;

import org.egov.tracer.model.CustomException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.dto.FailedLoginAttempt;
import org.egov.user.repository.builder.UserTypeQueryBuilder;
import org.egov.user.repository.rowmapper.UserResultSetExtractor;
import org.egov.user.repository.rowmapper.UserResultSetExtractorV2;
import org.egov.user.testsupport.FixedTestTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRepositoryMockTest {

    @Mock private RoleRepository roleRepository;
    @Mock private UserTypeQueryBuilder userTypeQueryBuilder;
    @Mock private AddressRepository addressRepository;
    @Mock private UserResultSetExtractor userResultSetExtractor;
    @Mock private UserResultSetExtractorV2 userResultSetExtractorV2;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock private AuditRepository auditRepository;
    @Mock private UserConfiguration userConfiguration;

    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        userRepository = new UserRepository(
                roleRepository,
                userTypeQueryBuilder,
                addressRepository,
                userResultSetExtractor,
                jdbcTemplate,
                namedParameterJdbcTemplate,
                auditRepository,
                userResultSetExtractorV2,
                userConfiguration);
    }

    private Set<Role> citizenRoleFromMdms() {
        return Set.of(Role.builder().code("CITIZEN").name("Citizen").description("Citizen").tenantId("pb").build());
    }

    private User sampleOldUser() {
        Role role = Role.builder().code("CITIZEN").tenantId("pb").build();
        return User.builder()
                .id(10L)
                .uuid("uuid-10")
                .username("user10")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .password("hash")
                .mobileNumber("9999999999")
                .active(true)
                .roles(new HashSet<>(Set.of(role)))
                .bloodGroup(BloodGroup.A_POSITIVE)
                .gender(Gender.MALE)
                .guardianRelation(GuardianRelation.FATHER)
                .accountLocked(false)
                .edittedCount(1)
                .isSpeciallyAbled(false)
                .build();
    }

    @Test
    void findUsersWithRole_delegatesToJdbc() {
        UserSearchCriteria criteria = UserSearchCriteria.builder().tenantId("pb").roleCodes(List.of("CITIZEN")).build();
        when(userTypeQueryBuilder.getQueryUserRoleSearch(any(), any())).thenReturn("SELECT ids");
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class), eq(Long.class))).thenReturn(List.of(5L));

        assertThat(userRepository.findUsersWithRole(criteria)).containsExactly(5L);
    }

    @Test
    void findAll_roleSearchWithMatches_enrichesRoles() {
        User user = User.builder().id(5L).tenantId("pb").roles(Set.of(Role.builder().code("CITIZEN").build())).build();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pb")
                .roleCodes(Collections.singletonList("CITIZEN"))
                .build();
        when(userTypeQueryBuilder.getQueryUserRoleSearch(any(), any())).thenReturn("role q");
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class), eq(Long.class))).thenReturn(List.of(5L));
        when(userTypeQueryBuilder.getQuery(any(), any())).thenReturn("user q");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(UserResultSetExtractor.class))).thenReturn(List.of(user));
        when(roleRepository.findRolesByCode(any(HashSet.class), eq("pb"))).thenReturn(citizenRoleFromMdms());

        List<User> result = userRepository.findAll(criteria);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getRoles().iterator().next().getName()).isEqualTo("Citizen");
    }

    @Test
    void findAll_roleSearchFiltersIntersectionWhenIdsPresent() {
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pb")
                .roleCodes(Collections.singletonList("CITIZEN"))
                .id(Arrays.asList(5L, 9L))
                .build();
        when(userTypeQueryBuilder.getQueryUserRoleSearch(any(), any())).thenReturn("role q");
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class), eq(Long.class))).thenReturn(List.of(5L, 6L));
        when(userTypeQueryBuilder.getQuery(any(), any())).thenReturn("user q");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(UserResultSetExtractor.class)))
                .thenReturn(List.of(User.builder().id(5L).build()));

        assertThat(userRepository.findAll(criteria)).hasSize(1);
    }

    @Test
    void findAll_roleSearchNoIntersection_returnsEmpty() {
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pb")
                .roleCodes(Collections.singletonList("CITIZEN"))
                .id(Collections.singletonList(99L))
                .build();
        when(userTypeQueryBuilder.getQueryUserRoleSearch(any(), any())).thenReturn("role q");
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class), eq(Long.class))).thenReturn(List.of(5L));

        assertThat(userRepository.findAll(criteria)).isEmpty();
    }

    @Test
    void findAllV2_usesV2Extractor() {
        UserSearchCriteria criteria = UserSearchCriteria.builder().tenantId("pb").build();
        when(userTypeQueryBuilder.getQueryV2(any(), any())).thenReturn("v2");
        when(jdbcTemplate.query(anyString(), any(Object[].class), eq(userResultSetExtractorV2)))
                .thenReturn(Collections.emptyList());

        assertThat(userRepository.findAllV2(criteria)).isEmpty();
    }

    @Test
    void create_assignsIdUuidAndPersists() {
        Role role = Role.builder().code("CITIZEN").tenantId("pb").build();
        User user = User.builder()
                .username("999")
                .tenantId("pb.city")
                .type(UserType.CITIZEN)
                .gender(Gender.FEMALE)
                .roles(new HashSet<>(Set.of(role)))
                .loggedInUserId(1L)
                .active(true)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(42L);
        when(roleRepository.findRolesByCode(any(HashSet.class), eq("pb"))).thenReturn(citizenRoleFromMdms());

        User saved = userRepository.create(user);

        assertThat(saved.getId()).isEqualTo(42L);
        assertThat(saved.getUuid()).isNotBlank();
        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.INSERT_USER_SQL), anyMap());
    }

    @Test
    void createWithoutRoles_skipsRoleInsert() {
        User user = User.builder()
                .username("solo")
                .tenantId("pb")
                .type(UserType.EMPLOYEE)
                .roles(new HashSet<>())
                .loggedInUserId(1L)
                .active(true)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(7L);

        userRepository.create(user);

        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.INSERT_USER_SQL), anyMap());
    }

    @Test
    void createWithAddressV2_persistsAddressesWhenMandatoryDisabled() {
        when(userConfiguration.getAddressMandatoryFieldsEnabled()).thenReturn(false);
        Address address = Address.builder().type(AddressType.PERMANENT).address("line").city("c").pinCode("1").build();
        Role role = Role.builder().code("CITIZEN").tenantId("pb").build();
        User user = User.builder()
                .username("addr")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .roles(new HashSet<>(Set.of(role)))
                .loggedInUserId(1L)
                .active(true)
                .addresses(new HashSet<>(Set.of(address)))
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(50L);
        when(roleRepository.findRolesByCode(any(HashSet.class), eq("pb"))).thenReturn(citizenRoleFromMdms());
        when(addressRepository.createAddressV2(any(), any(), anyString())).thenAnswer(inv -> inv.getArgument(0));

        userRepository.createWithAddressV2(user);

        verify(addressRepository).createAddressV2(eq(address), eq(50L), eq("pb"));
    }

    @Test
    void update_success_updatesRowAndAudit() {
        User oldUser = sampleOldUser();
        User updated = User.builder()
                .id(10L)
                .uuid("uuid-10")
                .name("New Name")
                .mobileNumber("8888888888")
                .active(true)
                .gender(Gender.TRANSGENDER)
                .bloodGroup(BloodGroup.O_POSITIVE)
                .guardianRelation(GuardianRelation.MOTHER)
                .type(UserType.CITIZEN)
                .identityVerifiedSource(UserConstants.IDENTITY_SOURCE_AADHAAR)
                .isIdentityVerified(true)
                .identityVerifiedDate(FixedTestTime.asDate())
                .roles(oldUser.getRoles())
                .build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap())).thenReturn(1);

        userRepository.update(updated, oldUser, 99L, "actor-uuid");

        verify(auditRepository).auditUser(oldUser, 99L, "actor-uuid");
    }

    @Test
    void update_zeroRows_throwsDataMismatch() {
        User oldUser = sampleOldUser();
        User updated = User.builder().name("x").roles(oldUser.getRoles()).build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap())).thenReturn(0);

        assertThatThrownBy(() -> userRepository.update(updated, oldUser, 1L, "u"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void update_digilockerRegistration_usesDigilockerSql() {
        User oldUser = sampleOldUser();
        User updated = User.builder()
                .digilockerRegistration(true)
                .identityVerifiedSource(UserConstants.IDENTITY_SOURCE_DIGILOCKER)
                .isIdentityVerified(true)
                .build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_DIGILOCKER_ID_SQL), anyMap())).thenReturn(1);

        userRepository.update(updated, oldUser, 1L, "u");

        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.UPDATE_DIGILOCKER_ID_SQL), anyMap());
    }

    @Test
    void update_roleChange_revalidatesAndUpdatesRoles() {
        User oldUser = sampleOldUser();
        Role newRole = Role.builder().code("EMPLOYEE").tenantId("pb").build();
        User updated = User.builder()
                .name("n")
                .tenantId("pb")
                .roles(new HashSet<>(Set.of(newRole)))
                .build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap())).thenReturn(1);
        when(roleRepository.findRolesByCode(any(HashSet.class), eq("pb"))).thenReturn(
                Set.of(Role.builder().code("EMPLOYEE").name("Emp").description("d").tenantId("pb").build()));

        userRepository.update(updated, oldUser, 1L, "u");

        verify(namedParameterJdbcTemplate).update(eq(org.egov.user.repository.builder.RoleQueryBuilder.DELETE_USER_ROLES), anyMap());
    }

    @Test
    void updateV2_success() {
        User oldUser = sampleOldUser();
        User updated = User.builder().name("v2").roles(oldUser.getRoles()).build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap())).thenReturn(1);

        userRepository.updateV2(updated, oldUser, 2L, "uuid-2");

        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap());
        assertThat(updated.getName()).isEqualTo("v2");
    }

    @Test
    void updateV2_zeroRows_throws() {
        User oldUser = sampleOldUser();
        User updated = User.builder().name("v2").roles(oldUser.getRoles()).build();
        when(namedParameterJdbcTemplate.update(eq(UserTypeQueryBuilder.UPDATE_USER_SQL), anyMap())).thenReturn(0);

        assertThatThrownBy(() -> userRepository.updateV2(updated, oldUser, 2L, "uuid-2"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void failedLoginAttempt_roundTrip() {
        FailedLoginAttempt attempt = new FailedLoginAttempt("u1", "1.2.3.4", 123L, true);
        when(namedParameterJdbcTemplate.query(anyString(), anyMap(), any(org.springframework.jdbc.core.RowMapper.class)))
                .thenReturn(List.of(attempt));

        userRepository.fetchFailedLoginAttemptsByUser("u1");
        assertThat(userRepository.fetchFailedAttemptsByUserAndTime("u1", 100L)).hasSize(1);

        userRepository.insertFailedLoginAttempt(attempt);
        userRepository.resetFailedLoginAttemptsForUser("u1");

        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.INSERT_FAILED_ATTEMPTS_SQL), anyMap());
        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.UPDATE_FAILED_ATTEMPTS_SQL), anyMap());
    }

    @Test
    void getTenantAndUuidLookups_handleNullBlankAndMissing() {
        assertThat(userRepository.getUserIdByUuid(null)).isNull();
        assertThat(userRepository.getTenantIdByUserId(null)).isNull();
        assertThat(userRepository.getTenantIdByUuid("")).isNull();
        assertThat(userRepository.getUuidByUserId(null)).isNull();

        when(namedParameterJdbcTemplate.queryForObject(anyString(), anyMap(), eq(String.class))).thenReturn("pb");
        assertThat(userRepository.getTenantIdByUserId(1L)).isEqualTo("pb");

        when(namedParameterJdbcTemplate.queryForObject(anyString(), anyMap(), eq(String.class)))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertThat(userRepository.getTenantIdByUuid("missing")).isNull();

        when(namedParameterJdbcTemplate.queryForObject(anyString(), anyMap(), eq(String.class)))
                .thenThrow(new RuntimeException("db"));
        assertThat(userRepository.getUuidByUserId(2L)).isNull();
    }

    @Test
    void updateLastLoginMethod_skipsBlankAndUpdatesWhenValid() {
        userRepository.updateLastLoginMethod(null, "OTP");
        userRepository.updateLastLoginMethod(5L, "  ");

        userRepository.updateLastLoginMethod(5L, "AADHAAR");
        verify(namedParameterJdbcTemplate).update(eq(UserTypeQueryBuilder.UPDATE_LAST_LOGIN_METHOD_SQL), anyMap());
    }

    @Test
    void create_invalidRole_throwsFromMdmsValidation() {
        Role role = Role.builder().code("UNKNOWN").tenantId("pb").build();
        User user = User.builder()
                .username("bad")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .roles(new HashSet<>(Set.of(role)))
                .loggedInUserId(1L)
                .build();
        when(roleRepository.findRolesByCode(any(HashSet.class), eq("pb"))).thenReturn(Collections.emptySet());

        assertThatThrownBy(() -> userRepository.create(user)).isInstanceOf(CustomException.class);
    }
}