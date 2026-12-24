package org.egov.wf.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorkflowConstantsTest {

    @Test
    void exposesSharedWorkflowConstants() {
        assertThat(WorkflowConstants.MDMS_WORKFLOW).isEqualTo("Workflow");
        assertThat(WorkflowConstants.CITIZEN_TYPE).isEqualTo("CITIZEN");
        assertThat(WorkflowConstants.UUID_REGEX).isNotBlank();
    }
}
