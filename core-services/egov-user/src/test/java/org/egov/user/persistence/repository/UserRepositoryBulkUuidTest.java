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

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for bulk UUID lookup batching in {@link UserRepository#getUuidsByUserIds(List)}.
 */
@ExtendWith(MockitoExtension.class)
class UserRepositoryBulkUuidTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        UserConfiguration userConfiguration = new UserConfiguration();
        ReflectionTestUtils.setField(userConfiguration, "uuidLookupBatchSize", 500);
        userRepository = new UserRepository(null, new UserTypeQueryBuilder(userConfiguration), null, null, null, namedParameterJdbcTemplate, null, null, userConfiguration);
    }

    @Test
    void getUuidsByUserIds_emptyOrNull_returnsEmptyWithoutQuerying() {
        assertThat(userRepository.getUuidsByUserIds(null)).isEmpty();
        assertThat(userRepository.getUuidsByUserIds(Collections.emptyList())).isEmpty();
        assertThat(userRepository.getUuidsByUserIds(Arrays.asList(null, null))).isEmpty();
        verifyNoInteractions(namedParameterJdbcTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUuidsByUserIds_moreThan500Ids_chunksIntoBatchesOf500() {
        List<Long> ids = LongStream.rangeClosed(1, 1001).boxed().collect(Collectors.toList());
        List<Integer> batchSizes = new ArrayList<>();

        doAnswer(invocation -> {
            MapSqlParameterSource params = invocation.getArgument(1);
            RowCallbackHandler handler = invocation.getArgument(2);
            List<Long> batchIds = (List<Long>) params.getValue("ids");
            batchSizes.add(batchIds.size());

            ResultSet rs = mock(ResultSet.class);
            Long firstId = batchIds.get(0);
            when(rs.getLong("id")).thenReturn(firstId);
            when(rs.getString("uuid")).thenReturn("uuid-" + firstId);
            handler.processRow(rs);
            return null;
        }).when(namedParameterJdbcTemplate)
                .query(anyString(), any(MapSqlParameterSource.class), any(RowCallbackHandler.class));

        Map<Long, String> result = userRepository.getUuidsByUserIds(ids);

        assertThat(batchSizes).containsExactly(500, 500, 1);
        assertThat(result).containsEntry(1L, "uuid-1")
                .containsEntry(501L, "uuid-501")
                .containsEntry(1001L, "uuid-1001");
        verify(namedParameterJdbcTemplate, times(3))
                .query(anyString(), any(MapSqlParameterSource.class), any(RowCallbackHandler.class));
    }
}
