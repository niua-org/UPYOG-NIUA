package org.egov.wf.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.repository.ServiceRequestRepository;
import org.egov.wf.web.models.user.UserDetailResponse;
import org.egov.wf.web.models.user.UserSearchRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class UserServiceCoverageTest {

    @Mock
    private WorkflowConfig config;
    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private ObjectMapper mapper;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(config, serviceRequestRepository, mapper);
        when(config.getUserHost()).thenReturn("http://localhost");
        when(config.getUserSearchEndpoint()).thenReturn("/user/_search");
    }

    @Test
    void searchUser_returnsUuidToUserMapAndParsesDateFields() {
        LinkedHashMap<String, Object> response = userResponseMap();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(response);
        when(mapper.convertValue(any(LinkedHashMap.class), eq(UserDetailResponse.class))).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            LinkedHashMap<String, Object> map = invocation.getArgument(0);
            @SuppressWarnings("unchecked")
            List<LinkedHashMap<String, Object>> users = (List<LinkedHashMap<String, Object>>) map.get("user");
            assertThat(users.get(0).get("createdDate")).isInstanceOf(Long.class);
            return UserDetailResponse.builder().user(List.of(User.builder().uuid("uuid-1").build())).build();
        });

        Map<String, User> users = userService.searchUser(new RequestInfo(), List.of("uuid-1"));
        assertThat(users).containsOnlyKeys("uuid-1");
    }

    @Test
    void searchUser_throwsWhenNoUsersReturned() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(new LinkedHashMap<>());
        when(mapper.convertValue(any(), eq(UserDetailResponse.class)))
                .thenReturn(UserDetailResponse.builder().user(new ArrayList<>()).build());

        assertThatThrownBy(() -> userService.searchUser(new RequestInfo(), List.of("missing")))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> assertThat(((CustomException) ex).getCode()).isEqualTo("INVALID USER"));
    }

    @Test
    void searchUser_throwsWhenObjectMapperCannotConvert() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(new LinkedHashMap<>());
        when(mapper.convertValue(any(), eq(UserDetailResponse.class))).thenThrow(new IllegalArgumentException("bad"));

        assertThatThrownBy(() -> userService.searchUser(new RequestInfo(), List.of("uuid-1")))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> assertThat(((CustomException) ex).getCode()).isEqualTo("IllegalArgumentException"));
    }

    @Test
    void searchUserUuidsBasedOnRoleCodes_returnsUuids() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(new LinkedHashMap<>());
        when(mapper.convertValue(any(), eq(UserDetailResponse.class)))
                .thenReturn(UserDetailResponse.builder()
                        .user(List.of(User.builder().uuid("uuid-1").build()))
                        .build());

        UserSearchRequest request = new UserSearchRequest();
        request.setRoleCodes(List.of("EMPLOYEE"));
        request.setRequestInfo(new RequestInfo());

        assertThat(userService.searchUserUuidsBasedOnRoleCodes(request)).containsExactly("uuid-1");
    }

    @Test
    void searchUserUuidsBasedOnRoleCodes_throwsWhenEmpty() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenReturn(new LinkedHashMap<>());
        when(mapper.convertValue(any(), eq(UserDetailResponse.class)))
                .thenReturn(UserDetailResponse.builder().user(null).build());

        UserSearchRequest request = new UserSearchRequest();
        request.setRoleCodes(List.of("EMPLOYEE"));

        assertThatThrownBy(() -> userService.searchUserUuidsBasedOnRoleCodes(request))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> assertThat(((CustomException) ex).getCode()).isEqualTo("INVALID USER"));
    }

    private LinkedHashMap<String, Object> userResponseMap() {
        Map<String, Object> userMap = new LinkedHashMap<>();
        userMap.put("uuid", "uuid-1");
        userMap.put("createdDate", "01-01-2020 10:00:00");
        userMap.put("lastModifiedDate", "02-01-2020 11:00:00");
        userMap.put("dob", "1990-05-15");
        userMap.put("pwdExpiryDate", "03-01-2021 12:00:00");

        LinkedHashMap<String, Object> response = new LinkedHashMap<>();
        response.put("user", List.of(userMap));
        return response;
    }
}
