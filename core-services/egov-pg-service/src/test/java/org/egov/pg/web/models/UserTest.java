package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;

@RunWith(MockitoJUnitRunner.class)
public class UserTest {

    @Test
    public void testBuilderGettersAndSetters() {
        User built = User.builder()
                .emailId("test")
                .mobileNumber("test")
                .tenantId("test")
                .userName("test")
                .uuid("test")
                .build();
        assertNotNull(built);
        assertEquals("test", built.getEmailId());
        built.setEmailId("test");
    }

    @Test
    public void testCopyConstructorFromContractUser() {
        org.egov.common.contract.request.User contractUser = org.egov.common.contract.request.User.builder()
                .id(1L)
                .uuid("uuid")
                .name("Name")
                .userName("user")
                .mobileNumber("9999999999")
                .emailId("a@b.com")
                .tenantId("pb")
                .build();
        User user = new User(contractUser);
        assertEquals(Long.valueOf(1L), user.getId());
        assertEquals("uuid", user.getUuid());
        assertEquals("Name", user.getName());
        assertEquals("pb", user.getTenantId());
    }

}
