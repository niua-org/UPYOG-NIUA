// generated-by: generate_per_class_unit_tests.py
package org.egov.garbageservice.util;

import org.egov.garbageservice.repository.IdGenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class IdgenUtilTest {

    @Mock
    private IdGenRepository idGenRepository;

    @InjectMocks
    private IdgenUtil subject;

    @Test
    void subject_whenConstructed_isNotNull() {
        assertThat(subject).isNotNull();
    }
}
