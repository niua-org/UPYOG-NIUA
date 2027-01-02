package org.upyog.family.persistence.builder;

import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests verifying SQL query generation in {@link UserIncomeQueryBuilder}.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
class UserIncomeQueryBuilderTest {

    private UserIncomeQueryBuilder queryBuilder;
    private FamilyConfiguration userConfiguration;

    @BeforeEach
    void setUp() {
        userConfiguration = mock(FamilyConfiguration.class);
        when(userConfiguration.getAssetSearchDefaultLimit()).thenReturn(50);
        when(userConfiguration.getAssetSearchMaxLimit()).thenReturn(100);
        when(userConfiguration.getAssetSearchDefaultOffset()).thenReturn(0);
        queryBuilder = new UserIncomeQueryBuilder(userConfiguration);
    }

    @Test
    @DisplayName("Should build income by user query with active status filter")
    void testBuildIncomeByUserQuery_Active() {
        String sql = queryBuilder.buildIncomeByUserQuery(true);
        assertNotNull(sql);
        assertTrue(sql.contains("WHERE i.user_uuid = :user_uuid"));
        assertTrue(sql.contains("AND i.status = 'ACTIVE'"));
        assertTrue(sql.contains("ORDER BY i.created_time DESC LIMIT 1"));
    }

    @Test
    @DisplayName("Should build income by user query with inactive status filter")
    void testBuildIncomeByUserQuery_Inactive() {
        String sql = queryBuilder.buildIncomeByUserQuery(false);
        assertNotNull(sql);
        assertTrue(sql.contains("WHERE i.user_uuid = :user_uuid"));
        assertTrue(sql.contains("AND i.status = 'INACTIVE'"));
        assertTrue(sql.contains("ORDER BY i.created_time DESC LIMIT 1"));
    }

    @Test
    @DisplayName("Should build income by user query without status filter when active is null")
    void testBuildIncomeByUserQuery_AllStatus() {
        String sql = queryBuilder.buildIncomeByUserQuery(null);
        assertNotNull(sql);
        assertTrue(sql.contains("WHERE i.user_uuid = :user_uuid"));
        assertFalse(sql.contains("AND i.status ="));
        assertTrue(sql.contains("ORDER BY i.created_time DESC LIMIT 1"));
    }

    @Test
    @DisplayName("Should return valid active income ID selection query")
    void testStaticQueries() {
        assertNotNull(UserIncomeQueryBuilder.SELECT_ACTIVE_INCOME_ID_BY_USER_SQL);
        assertTrue(UserIncomeQueryBuilder.SELECT_ACTIVE_INCOME_ID_BY_USER_SQL.contains("FROM ug_user_income"));
    }

    @Test
    @DisplayName("Should build default active status search query with default limit and offset")
    void testBuildSearchQuery_DefaultLimitAndOffset() {
        Map<String, Object> params = new HashMap<>();
        IncomeSearchCriteria criteria = IncomeSearchCriteria.builder()
                .userUuid("user-uuid-001")
                .tenantId("pg.citya")
                .build();

        String sql = queryBuilder.buildSearchQuery(criteria, params);

        assertNotNull(sql);
        assertTrue(sql.contains("i.user_uuid = :user_uuid"));
        assertTrue(sql.contains("i.tenant_id = :tenant_id"));
        assertTrue(sql.contains("LIMIT :limit OFFSET :offset"));
        assertEquals("user-uuid-001", params.get("user_uuid"));
        assertEquals("pg.citya", params.get("tenant_id"));
        assertEquals(queryBuilder.getDefaultSearchLimit(), params.get("limit"));
        assertEquals(queryBuilder.getDefaultSearchOffset(), params.get("offset"));
    }

    @Test
    @DisplayName("Should cap search limit to MAX_SEARCH_LIMIT when input exceeds cap")
    void testBuildSearchQuery_CapSearchLimit() {
        Map<String, Object> params = new HashMap<>();
        IncomeSearchCriteria criteria = IncomeSearchCriteria.builder()
                .userUuid("user-uuid-001")
                .limit(500)
                .offset(25)
                .build();

        String sql = queryBuilder.buildSearchQuery(criteria, params);

        assertTrue(sql.contains("LIMIT :limit OFFSET :offset"));
        assertEquals(queryBuilder.getMaxSearchLimit(), params.get("limit"));
        assertEquals(25, params.get("offset"));
    }

    @Test
    @DisplayName("Should use income search pagination limits from FamilyConfiguration when configured")
    void testBuildSearchQuery_CustomConfiguration() {
        org.upyog.family.config.FamilyConfiguration config = org.upyog.family.config.FamilyConfiguration.builder()
                .assetSearchDefaultLimit(20)
                .assetSearchMaxLimit(60)
                .assetSearchDefaultOffset(8)
                .build();
        UserIncomeQueryBuilder customBuilder = new UserIncomeQueryBuilder(config);
        Map<String, Object> params = new HashMap<>();
        customBuilder.buildSearchQuery(IncomeSearchCriteria.builder().userUuid("user-1").build(), params);
        assertEquals(20, params.get("limit"));
        assertEquals(8, params.get("offset"));

        Map<String, Object> cappedParams = new HashMap<>();
        customBuilder.buildSearchQuery(IncomeSearchCriteria.builder().userUuid("user-1").limit(200).build(), cappedParams);
        assertEquals(60, cappedParams.get("limit"));
    }

    @Test
    @DisplayName("Null criteria defaults to ACTIVE status filter")
    void testBuildSearchQuery_NullCriteria() {
        Map<String, Object> params = new HashMap<>();
        String sql = queryBuilder.buildSearchQuery(null, params);
        assertTrue(sql.contains("AND i.status = 'ACTIVE'"));
        assertEquals(queryBuilder.getDefaultSearchLimit(), params.get("limit"));
        assertEquals(queryBuilder.getDefaultSearchOffset(), params.get("offset"));
    }

    @Test
    @DisplayName("Status ALL omits active filter and includeDeactivated keeps all rows")
    void testBuildSearchQuery_StatusAllAndIncludeDeactivated() {
        Map<String, Object> allParams = new HashMap<>();
        String allSql = queryBuilder.buildSearchQuery(IncomeSearchCriteria.builder().status("ALL").build(), allParams);
        assertFalse(allSql.contains("AND i.status = 'ACTIVE'"));
        assertFalse(allSql.contains("AND i.status = :status"));

        Map<String, Object> deactivatedParams = new HashMap<>();
        String deactivatedSql = queryBuilder.buildSearchQuery(
                IncomeSearchCriteria.builder().includeDeactivated(true).build(), deactivatedParams);
        assertFalse(deactivatedSql.contains("AND i.status = 'ACTIVE'"));
    }
}
