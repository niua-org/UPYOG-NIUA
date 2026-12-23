package org.egov.user.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.user.domain.model.User;
import org.egov.user.domain.service.BulkUserService;
import org.egov.user.web.contract.factory.ResponseInfoFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BulkUserControllerTest {

    @Mock
    private BulkUserService bulkUserService;
    @Mock
    private ResponseInfoFactory responseInfoFactory;

    private BulkUserController controller;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        controller = new BulkUserController(bulkUserService, responseInfoFactory, mapper);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), anyBoolean()))
                .thenReturn(org.egov.common.contract.response.ResponseInfo.builder().status("200").build());
    }

    @Test
    void createUsersInBulk_emptyUsers_returnsEmptyLists() {
        Map<String, Object> body = new HashMap<>();
        body.put("RequestInfo", RequestInfo.builder().build());
        body.put("users", List.of());

        Map<String, Object> response = controller.createUsersInBulk(body);

        assertThat(response.get("users")).isEqualTo(List.of());
        assertThat(response.get("errors")).isEqualTo(List.of());
    }

    @Test
    void createUsersInBulk_delegatesToService() {
        User created = User.builder().id(1L).uuid("uuid-1").username("u1").build();
        BulkUserService.Result serviceResult = new BulkUserService.Result(List.of(created), List.of());
        when(bulkUserService.createUsersBulk(any(), any())).thenReturn(serviceResult);

        Map<String, Object> body = new HashMap<>();
        body.put("RequestInfo", RequestInfo.builder().build());
        body.put("users", List.of(User.builder().username("u1").build()));

        Map<String, Object> response = controller.createUsersInBulk(body);

        @SuppressWarnings("unchecked")
        List<User> users = (List<User>) response.get("users");
        assertThat(users).containsExactly(created);
    }
}