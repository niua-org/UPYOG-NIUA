// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.service.impl;

import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.DemandRepository;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.service.DemandService;
import org.egov.garbageservice.service.NotificationService;
import org.egov.garbageservice.service.PropertyService;
import org.egov.garbageservice.service.UserService;
import org.egov.garbageservice.service.WorkflowService;
import org.egov.garbageservice.util.IdgenUtil;
import org.egov.garbageservice.util.ResponseInfoFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class GarbageServiceImplTest {

    @Mock
    private GarbageRepository garbageRepository;

    @Mock
    private UserService userService;

    @Mock
    private PropertyService propertyService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private DemandRepository demandRepository;

    @Mock
    private DemandService demandService;

    @Mock
    private IdgenUtil idgenUtil;

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @Mock
    private GarbageServiceConfig config;

    @InjectMocks
    private GarbageServiceImpl subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }
}
