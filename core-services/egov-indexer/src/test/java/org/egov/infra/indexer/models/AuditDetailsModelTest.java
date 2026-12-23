package org.egov.infra.indexer.models;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditDetailsModelTest {

    @Test
    void toString_indentsNullFields() {
        AuditDetails empty = new AuditDetails();
        assertThat(empty.toString()).contains("null");
    }

    @Test
    void builder_andEquality() {
        AuditDetails left = AuditDetails.builder()
                .createdBy("u1")
                .createdTime(1L)
                .lastModifiedBy("u1")
                .lastModifiedTime(2L)
                .build();
        AuditDetails right = AuditDetails.builder()
                .createdBy("u1")
                .createdTime(1L)
                .lastModifiedBy("u1")
                .lastModifiedTime(2L)
                .build();
        AuditDetails different = AuditDetails.builder().createdBy("u2").build();

        assertThat(left).isEqualTo(right).hasSameHashCodeAs(right);
        assertThat(left).isNotEqualTo(different);
        assertThat(left.toString()).contains("u1");
    }

    @Test
    void equals_handlesIdentityNullAndTypeMismatch() {
        AuditDetails details = AuditDetails.builder().createdBy("u1").build();
        assertThat(details.equals(details)).isTrue();
        assertThat(details.equals(null)).isFalse();
        assertThat(details.equals("other")).isFalse();
    }

    @Test
    void equals_detectsEachFieldDifference() {
        AuditDetails base = AuditDetails.builder().createdBy("a").lastModifiedBy("b").createdTime(1L).lastModifiedTime(2L).build();
        assertThat(base).isNotEqualTo(AuditDetails.builder().createdBy("x").lastModifiedBy("b").createdTime(1L).lastModifiedTime(2L).build());
        assertThat(base).isNotEqualTo(AuditDetails.builder().createdBy("a").lastModifiedBy("x").createdTime(1L).lastModifiedTime(2L).build());
        assertThat(base).isNotEqualTo(AuditDetails.builder().createdBy("a").lastModifiedBy("b").createdTime(9L).lastModifiedTime(2L).build());
        assertThat(base).isNotEqualTo(AuditDetails.builder().createdBy("a").lastModifiedBy("b").createdTime(1L).lastModifiedTime(9L).build());
        assertThat(base.toString()).contains("lastModifiedTime");
    }

    @Test
    void fluentSetters_mutateFields() {
        AuditDetails details = new AuditDetails()
                .createdBy("c")
                .lastModifiedBy("m")
                .createdTime(1L)
                .lastModifiedTime(2L);
        assertThat(details.getCreatedBy()).isEqualTo("c");
        assertThat(details.getLastModifiedTime()).isEqualTo(2L);
    }
}
