package org.egov.user.repository.builder;

import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.UserSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for pagination and limit behavior in {@link UserTypeQueryBuilder}.
 */
class UserTypeQueryBuilderPaginationTest {

    private UserTypeQueryBuilder queryBuilder;

    @BeforeEach
    void setUp() {
        UserConfiguration userConfiguration = new UserConfiguration();
        ReflectionTestUtils.setField(userConfiguration, "userSearchMaxLimit", 500);
        queryBuilder = new UserTypeQueryBuilder(userConfiguration);
    }

    @Test
    void getQueryUserRoleSearch_usesMaxLimitAndDeterministicOrderIgnoringPageSize() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pg.citya")
                .roleCodes(Collections.singletonList("CITIZEN"))
                .limit(10)
                .build();

        String sql = queryBuilder.getQueryUserRoleSearch(criteria, params);

        assertThat(sql).endsWith(" ORDER BY user_id LIMIT ?");
        assertThat(params).containsExactly("pg.citya", "CITIZEN", 500);
    }

    @Test
    void getQuery_nullLimitWithoutExplicitIds_capsAtMaxLimit() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pg.citya")
                .build();

        String sql = queryBuilder.getQuery(criteria, params);

        assertThat(sql).contains("offset_ > ? AND offset_ <= ?");
        assertThat(params).containsExactly("pg.citya", 0, 500);
    }

    @Test
    void getQuery_limitExceedingMax_capsAtMaxLimit() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pg.citya")
                .limit(1000)
                .offset(20)
                .build();

        String sql = queryBuilder.getQuery(criteria, params);

        assertThat(sql).contains("offset_ > ? AND offset_ <= ?");
        assertThat(params).containsExactly("pg.citya", 20, 520);
    }

    @Test
    void getQuery_explicitUuidListWithoutLimit_skipsPaginationCap() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pg.citya")
                .uuid(List.of("u-1", "u-2"))
                .build();

        String sql = queryBuilder.getQuery(criteria, params);

        assertThat(sql).doesNotContain("offset_ > ? AND offset_ <= ?");
        assertThat(params).containsExactly("pg.citya", "u-1", "u-2");
    }
}
