package org.egov.pg.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class WorkflowDetailsRequestTest {

    @Test
    public void testBuilderGettersAndSetters() {
        WorkflowDetailsRequest built = WorkflowDetailsRequest.builder()
                .action("test")
                .businessKey("test")
                .comments("test")
                .receiptNumber("test")
                .state("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getAction());
        built.setAction("test");
    }

    @Test
    public void testEqualsAndHashCode() {
        WorkflowDetailsRequest a = WorkflowDetailsRequest.builder().build();
        WorkflowDetailsRequest b = WorkflowDetailsRequest.builder().build();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testToString() {
        assertNotNull(WorkflowDetailsRequest.builder().build().toString());
    }

}
