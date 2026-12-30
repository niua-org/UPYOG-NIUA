// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.service;

import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.ServiceRequestRepository;
import org.egov.garbageservice.util.UserUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private GarbageServiceConfig config;

    @Mock
    private UserUtil userUtil;

    @InjectMocks
    private UserService subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }
}
