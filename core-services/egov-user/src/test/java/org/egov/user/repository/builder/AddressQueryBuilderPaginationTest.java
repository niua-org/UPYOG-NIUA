package org.egov.user.repository.builder;

import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.AddressSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for pagination behavior in {@link AddressQueryBuilder}.
 */
class AddressQueryBuilderPaginationTest {

    private AddressQueryBuilder queryBuilder;

    @BeforeEach
    void setUp() {
        UserConfiguration userConfiguration = new UserConfiguration();
        ReflectionTestUtils.setField(userConfiguration, "addressSearchMaxLimit", 500);
        queryBuilder = new AddressQueryBuilder(userConfiguration);
    }

    @Test
    void getAddressQuery_nullOrInvalidLimit_defaultsTo500() {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getAddressQuery(AddressSearchCriteria.builder().tenantId("pg.citya").build(), params);

        assertThat(sql).endsWith(" ORDER BY uadd.id LIMIT ? OFFSET ?");
        assertThat(params).containsExactly("pg.citya", "pg", 500, 0);
    }

    @Test
    void getAddressQuery_limitAbove500_capsAt500() {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getAddressQuery(
                AddressSearchCriteria.builder().tenantId("pg").limit(2000).offset(-5).build(), params);

        assertThat(sql).endsWith(" ORDER BY uadd.id LIMIT ? OFFSET ?");
        assertThat(params).containsExactly("pg", "pg.%", 500, 0);
    }

    @Test
    void getAddressQuery_validLimitAndOffset_preservesValues() {
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getAddressQuery(
                AddressSearchCriteria.builder().tenantId("pg").limit(50).offset(100).build(), params);

        assertThat(sql).endsWith(" ORDER BY uadd.id LIMIT ? OFFSET ?");
        assertThat(params).containsExactly("pg", "pg.%", 50, 100);
    }
}
