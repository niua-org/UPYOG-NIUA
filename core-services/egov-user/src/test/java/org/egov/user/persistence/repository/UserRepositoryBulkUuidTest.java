package org.egov.user.persistence.repository;

import org.egov.user.config.UserConfiguration;
import org.egov.user.repository.builder.UserTypeQueryBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UserRepositoryBulkUuidTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        UserConfiguration userConfiguration = new UserConfiguration();
        ReflectionTestUtils.setField(userConfiguration, "uuidLookupBatchSize", 500);
        userRepository = new UserRepository(null, new UserTypeQueryBuilder(), null, null, null, namedParameterJdbcTemplate, null, null, userConfiguration);
    }

    @Test
    void getUuidsByUserIds_emptyOrNull_returnsEmptyWithoutQuerying() {
        assertThat(userRepository.getUuidsByUserIds(null)).isEmpty();
        assertThat(userRepository.getUuidsByUserIds(Collections.emptyList())).isEmpty();
        assertThat(userRepository.getUuidsByUserIds(Arrays.asList(null, null))).isEmpty();
        verifyNoInteractions(namedParameterJdbcTemplate);
    }

    @Test
    void getUuidsByUserIds_moreThan500Ids_chunksIntoBatchesOf500() {
        List<Long> ids = LongStream.rangeClosed(1, 1001).boxed().collect(Collectors.toList());

        Map<Long, String> result = userRepository.getUuidsByUserIds(ids);

        assertThat(result).isNotNull();
        verify(namedParameterJdbcTemplate, times(3))
                .query(anyString(), any(MapSqlParameterSource.class), any(RowCallbackHandler.class));
    }
}
