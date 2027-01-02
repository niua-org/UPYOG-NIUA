package org.egov.pg.web.models;

import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import java.util.Collections;

import static junit.framework.TestCase.assertNotNull;

public class UserResponseTest {

    @Test
    public void allArgsConstructorTest() {
        UserResponse response = new UserResponse(new ResponseInfo(), Collections.emptyList());
        assertNotNull(response.getResponseInfo());
        assertNotNull(response.getUser());
    }
}