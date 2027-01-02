package org.egov.user.repository.builder;

import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.model.enums.UserType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UserTypeQueryBuilderTest {

    private UserTypeQueryBuilder builder;

    @BeforeEach
    void setUp() {
        UserConfiguration userConfiguration = new UserConfiguration();
        ReflectionTestUtils.setField(userConfiguration, "userSearchMaxLimit", 500);
        builder = new UserTypeQueryBuilder(userConfiguration);
    }

    @Test
    void getQuery_emptyCriteria_returnsBaseSelect() {
        List<Object> params = new ArrayList<>();
        String sql = builder.getQuery(UserSearchCriteria.builder().build(), params);

        assertThat(sql)
                .contains("FROM eg_user userdata")
                .contains("offset_");
        assertThat(params).containsExactly(0, 500);
    }

    @Test
    void getQuery_withFilters_bindsParameters() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId(" pb ")
                .userName(" alice ")
                .userNames(Arrays.asList("a", "b"))
                .name(" fuzzy ")
                .fuzzyLogic(true)
                .active(true)
                .emailId(" e@x.com ")
                .mobileNumber("999")
                .alternatemobilenumber("888")
                .aadhaarNumber("1111")
                .type(UserType.CITIZEN)
                .uuid(Arrays.asList("uuid-1", "uuid-2"))
                .id(Arrays.asList(1L, 2L))
                .sort(Arrays.asList("name desc"))
                .offset(10)
                .limit(5)
                .build();

        String sql = builder.getQuery(criteria, params);

        assertThat(sql)
                .contains("WHERE")
                .contains("ORDER BY userdata.name desc")
                .contains("offset_");
        assertThat(params).contains("pb", "alice", true, "e@x.com", "999", "888", "1111", "CITIZEN");
        assertThat(params).contains("%fuzzy%");
    }

    @Test
    void getQuery_invalidSort_fallsBackToName() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pb")
                .sort(Arrays.asList("password desc"))
                .build();

        String sql = builder.getQuery(criteria, params);
        assertThat(sql).contains("ORDER BY userdata.name");
    }

    @Test
    void getQueryUserRoleSearch_addsRoleFilters() {
        List<Object> params = new ArrayList<>();
        UserSearchCriteria criteria = UserSearchCriteria.builder()
                .tenantId("pb")
                .roleCodes(Arrays.asList("CITIZEN", "EMPLOYEE"))
                .build();

        String sql = builder.getQueryUserRoleSearch(criteria, params);

        assertThat(sql)
                .contains("ur.role_tenantid = ?")
                .contains("ur.role_code IN");
        assertThat(params).contains("pb", "CITIZEN", "EMPLOYEE");
    }

    @Test
    void getQueryV2_buildsWithPagination() {
        List<Object> params = new ArrayList<>();
        String sql = builder.getQueryV2(UserSearchCriteria.builder().tenantId("pb").limit(20).offset(0).build(), params);

        assertThat(sql).contains("FROM eg_user userdata");
        assertThat(params).isNotEmpty();
    }
}