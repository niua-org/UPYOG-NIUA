package org.egov.access.persistence.repository.querybuilder;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class BaseQueryBuilderTest {

    @Test
    public void defaultGetParametersReturnsEmptyArray() {
        BaseQueryBuilder builder = () -> "SELECT 1";
        assertThat(builder.getParameters()).isEmpty();
    }
}