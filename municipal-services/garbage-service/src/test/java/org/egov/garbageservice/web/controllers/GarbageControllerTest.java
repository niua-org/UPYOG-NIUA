// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.web.controllers;

import org.egov.garbageservice.service.GarbageService;
import org.egov.garbageservice.service.Scheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class GarbageControllerTest {

    @Mock
    private GarbageService garbageService;

    @Mock
    private Scheduler scheduler;

    @InjectMocks
    private GarbageController subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }
}
