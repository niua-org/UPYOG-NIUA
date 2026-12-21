// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.ServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class PropertyServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private ObjectMapper mapper;

    @Mock
    private GarbageServiceConfig config;

    @InjectMocks
    private PropertyService subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }
}
