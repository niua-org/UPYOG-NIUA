package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProcessInstanceSearchCriteriaIsNullTest {

    @Test
    void isNullWhenAllSearchFieldsAbsent() {
        assertThat(new ProcessInstanceSearchCriteria().isNull()).isTrue();
    }

    @Test
    void isNullFalseWhenAnyIdentifierPresent() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        criteria.setBusinessIds(List.of("BIZ-1"));
        assertThat(criteria.isNull()).isFalse();

        criteria = new ProcessInstanceSearchCriteria();
        criteria.setIds(List.of("id-1"));
        assertThat(criteria.isNull()).isFalse();

        criteria = new ProcessInstanceSearchCriteria();
        criteria.setAssignee("user");
        assertThat(criteria.isNull()).isFalse();

        criteria = new ProcessInstanceSearchCriteria();
        criteria.setStatus(List.of("ACTIVE"));
        assertThat(criteria.isNull()).isFalse();
    }
}
