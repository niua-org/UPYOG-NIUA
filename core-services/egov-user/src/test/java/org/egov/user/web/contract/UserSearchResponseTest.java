package org.egov.user.web.contract;

import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class UserSearchResponseTest {

    @Test
    void constructorAndGetters() {
        ResponseInfo responseInfo = ResponseInfo.builder().status("successful").build();
        UserSearchResponseContent content = new UserSearchResponseContent();
        content.setId(1L);

        UserSearchResponse response = new UserSearchResponse(responseInfo, List.of(content));

        assertSame(responseInfo, response.getResponseInfo());
        assertEquals(1, response.getUserSearchResponseContent().size());
        assertEquals(1L, response.getUserSearchResponseContent().get(0).getId());
    }

    @Test
    void noArgsConstructor() {
        UserSearchResponse response = new UserSearchResponse();
        assertEquals(null, response.getResponseInfo());
    }
}