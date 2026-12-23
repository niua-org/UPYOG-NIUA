package org.egov.infra.indexer.custom.bpa;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowCoverageTest {

    @Test
    void fluentMutators_andCollectionAdders_coverNullInitBranches() {
        Workflow workflow = new Workflow();
        workflow.action("APPROVE");
        workflow.comments("ok");
        workflow.addAssignesItem("user-1");
        workflow.addVarificationDocumentsItem(new Document());

        assertThat(workflow.getAssignes()).containsExactly("user-1");
        assertThat(workflow.getVarificationDocuments()).hasSize(1);
        assertThat(workflow.toString()).contains("action");
    }

    @Test
    void equalsHashCode_andIndentedNullBranch() {
        Document doc = new Document();
        Workflow left = Workflow.builder()
                .action("a")
                .assignes(List.of("u"))
                .comments("c")
                .varificationDocuments(List.of(doc))
                .build();
        Workflow right = Workflow.builder()
                .action("a")
                .assignes(List.of("u"))
                .comments("c")
                .varificationDocuments(List.of(doc))
                .build();

        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        assertThat(left.equals(null)).isFalse();
        assertThat(left.equals("other")).isFalse();
        assertThat(left.equals(left)).isTrue();

        Workflow mismatch = Workflow.builder().action("b").build();
        assertThat(left).isNotEqualTo(mismatch);

        Workflow nullFields = new Workflow();
        nullFields.hashCode();
        assertThat(nullFields.toString()).contains("null");
    }
}