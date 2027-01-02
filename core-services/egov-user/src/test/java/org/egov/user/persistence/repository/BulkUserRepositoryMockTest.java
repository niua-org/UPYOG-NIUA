package org.egov.user.persistence.repository;

import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import org.egov.user.testsupport.FixedTestTime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BulkUserRepositoryMockTest {

    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock private JdbcTemplate jdbcTemplate;

    private BulkUserRepository repository;

    @BeforeEach
    void setUp() {
        repository = new BulkUserRepository(namedParameterJdbcTemplate, jdbcTemplate);
    }

    @Test
    void findExistingUsernames_emptyInput_returnsEmpty() {
        assertThat(repository.findExistingUsernames(null, null)).isEmpty();
        assertThat(repository.findExistingUsernames(Collections.emptyList(), "pb")).isEmpty();
    }

    @Test
    void findExistingUsernames_queriesDatabase() {
        User user = User.builder().username("alice").tenantId("pb").type(UserType.CITIZEN).build();
        when(namedParameterJdbcTemplate.queryForList(anyString(), any(org.springframework.jdbc.core.namedparam.SqlParameterSource.class), eq(String.class)))
                .thenReturn(List.of("alice"));

        Set<String> existing = repository.findExistingUsernames(List.of(user), "pb");

        assertThat(existing).containsExactly("alice");
    }

    @Test
    void createBulk_assignsIdsAndBatchInserts() {
        Role role = Role.builder().code("CITIZEN").tenantId("pb").build();
        User user = User.builder()
                .uuid("uuid-1")
                .username("bulk1")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .gender(Gender.MALE)
                .bloodGroup(BloodGroup.A_POSITIVE)
                .guardianRelation(GuardianRelation.FATHER)
                .roles(new java.util.HashSet<>(Set.of(role)))
                .active(true)
                .createdDate(FixedTestTime.asDate())
                .lastModifiedDate(FixedTestTime.asDate())
                .loggedInUserId(1L)
                .build();

        when(jdbcTemplate.queryForList(anyString(), eq(Long.class), anyInt())).thenReturn(List.of(100L));

        repository.createBulk(List.of(user));

        assertThat(user.getId()).isEqualTo(100L);
        verify(namedParameterJdbcTemplate, org.mockito.Mockito.atLeastOnce())
                .batchUpdate(anyString(), any(SqlParameterSource[].class));
    }
}