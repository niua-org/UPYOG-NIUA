package org.egov.infra.mdms.repository.querybuilder;

import org.egov.infra.mdms.model.MdmsCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MdmsDataQueryBuilderTest {

    private MdmsDataQueryBuilder queryBuilder;

    @BeforeEach
    void setUp() {
        queryBuilder = new MdmsDataQueryBuilder();
    }

    @Test
    void getMdmsDataSearchQuery_withTenantAndActiveFlag() {
        MdmsCriteria criteria = MdmsCriteria.builder()
                .tenantId("pg.citya")
                .isActive(true)
                .build();
        List<Object> params = new ArrayList<>();

        String sql = queryBuilder.getMdmsDataSearchQuery(criteria, params);

        assertThat(sql)
                .contains("data.tenantid LIKE ?")
                .contains("data.isactive = ?");
        assertThat(params).contains("pg.citya%", true);
    }

    @Test
    void getMdmsDataSearchQuery_withIdsAndUniqueIdentifierAndSchemaCodes() {
        MdmsCriteria criteria = MdmsCriteria.builder()
                .tenantId("pg")
                .ids(new java.util.LinkedHashSet<>(List.of("id-1")))
                .uniqueIdentifier("uid-1")
                .schemaCodeFilterMap(Map.of("common.StateInfo", "x"))
                .build();
        List<Object> params = new ArrayList<>();

        String sql = queryBuilder.getMdmsDataSearchQuery(criteria, params);

        assertThat(sql)
                .contains("data.id IN")
                .contains("data.uniqueidentifier = ?")
                .contains("data.schemacode IN")
                .contains("order by data.createdtime desc");
        assertThat(params).contains("pg%", "id-1", "uid-1", "common.StateInfo");
    }
}
