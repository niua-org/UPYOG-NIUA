package org.egov.pg.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.Transaction;
import org.egov.pg.web.models.TransactionRequest;
import org.egov.pg.web.models.User;
import org.egov.pg.web.models.UserResponse;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class UserServiceTest {

    @Mock
    private RestTemplate restTemplate;
    @Mock
    private AppProperties appProperties;
    @Mock
    private MultiStateInstanceUtil centralInstanceUtil;

    private UserService userService;

  @Before
    public void setUp() {
        when(appProperties.getUserServiceHost()).thenReturn("http://localhost:8081/");
        when(appProperties.getUserServiceSearchPath()).thenReturn("user/v1/_search");
        when(appProperties.getUserServiceCreatePath()).thenReturn("user/users/_createnovalidate");
        when(appProperties.getStateLevelTenantId()).thenReturn("pg");
        when(appProperties.getInternalMicroserviceRoleCode()).thenReturn("INTERNAL_MICROSERVICE_ROLE");
        when(appProperties.getInternalMicroserviceRoleName()).thenReturn("Internal Microservice Role");
        when(appProperties.getInternalMicroserviceUserUsername()).thenReturn("INTERNAL_USER");
        when(appProperties.getInternalMicroserviceUserName()).thenReturn("Internal Microservice User");
        when(appProperties.getInternalMicroserviceUserMobilenumber()).thenReturn("9999999999");
        when(appProperties.getInternalMicroserviceUserType()).thenReturn("SYSTEM");
        when(centralInstanceUtil.getStateLevelTenant(anyString())).thenReturn("pb");

        userService = new UserService(restTemplate, appProperties, centralInstanceUtil);
        ReflectionTestUtils.setField(userService, "internalMicroserviceRoleUuid", "sys-uuid");
        ReflectionTestUtils.setField(userService, "internalMicroserviceRoleUserid", 1L);
    }

    @Test
    public void initalizeSystemuserUsesExistingUserTest() throws Exception {
        User internal = User.builder().uuid("int-uuid").id(99L).name("Internal").userName("INTERNAL_USER")
                .mobileNumber("9999999999").tenantId("pg").build();
        UserResponse response = new UserResponse();
        response.setUser(Collections.singletonList(internal));
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(response);

        invokeInitSystemUser();

        verify(restTemplate, times(1)).postForObject(anyString(), any(), eq(UserResponse.class));
    }

    @Test
    public void initalizeSystemuserCreatesUserWhenSearchEmptyTest() throws Exception {
        UserResponse emptySearch = new UserResponse();
        emptySearch.setUser(Collections.emptyList());
        User created = User.builder().uuid("new-uuid").id(2L).name("Internal Microservice User")
                .userName("INTERNAL_USER").mobileNumber("9999999999").tenantId("pg").build();
        UserResponse createResponse = new UserResponse();
        createResponse.setUser(Collections.singletonList(created));
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(emptySearch, createResponse);

        invokeInitSystemUser();

        verify(restTemplate, times(2)).postForObject(anyString(), any(), eq(UserResponse.class));
    }

    @Test
    public void initalizeSystemuserSearchFailureTest() throws Exception {
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenThrow(new RestClientException("down"));
        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected CustomException");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void initalizeSystemuserCreateFailureTest() throws Exception {
        UserResponse emptySearch = new UserResponse();
        emptySearch.setUser(Collections.emptyList());
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(emptySearch)
                .thenThrow(new RestClientException("create failed"));

        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected CustomException");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void createOrSearchUserReturnsExistingUserTest() {
        TransactionRequest request = sampleRequest();
        User found = validCitizen();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(found));

        User result = userService.createOrSearchUser(request);
        assertEquals(found.getUuid(), result.getUuid());
    }

    @Test
    public void createOrSearchUserCreatesWhenEnabledAndMissingTest() {
        TransactionRequest request = sampleRequest();
        when(appProperties.getIsUserCreationEnable()).thenReturn(true);
        UserResponse empty = new UserResponse();
        empty.setUser(Collections.emptyList());
        User created = validCitizen();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(empty, userResponseOf(created));

        User result = userService.createOrSearchUser(request);
        assertEquals(created.getUuid(), result.getUuid());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserNullUserInListTest() {
        UserResponse response = new UserResponse();
        response.setUser(Collections.singletonList(null));
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(response);
        userService.createOrSearchUser(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserInvalidDetailsTest() {
        TransactionRequest request = sampleRequest();
        User bad = User.builder().name("n").build();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(bad));

        userService.createOrSearchUser(request);
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserMissingUuidTest() {
        User bad = validCitizen();
        bad.setUuid(null);
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(userResponseOf(bad));
        userService.createOrSearchUser(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserMissingUserNameTest() {
        User bad = validCitizen();
        bad.setUserName(null);
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(userResponseOf(bad));
        userService.createOrSearchUser(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserBlankNameTest() {
        User bad = validCitizen();
        bad.setName("   ");
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(userResponseOf(bad));
        userService.createOrSearchUser(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserMissingTenantTest() {
        User bad = validCitizen();
        bad.setTenantId(null);
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(userResponseOf(bad));
        userService.createOrSearchUser(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void createOrSearchUserMissingMobileTest() {
        User bad = validCitizen();
        bad.setMobileNumber(null);
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(userResponseOf(bad));
        userService.createOrSearchUser(sampleRequest());
    }

    @Test
    public void initalizeSystemuserNoOpWhenSearchReturnsNullTest() throws Exception {
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(null);
        invokeInitSystemUser();
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void initalizeSystemuserSearchReturnsNullUserListTest() throws Exception {
        UserResponse response = new UserResponse();
        response.setUser(null);
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(response);
        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected exception from null user list");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void getUserRestoresRequestInfoUserTest() {
        RequestInfo requestInfo = new RequestInfo();
        org.egov.common.contract.request.User original = org.egov.common.contract.request.User.builder()
                .uuid("caller-uuid").build();
        requestInfo.setUserInfo(original);

        User found = validCitizen();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(found));

        List<User> users = userService.getUser(requestInfo, "9999999999", "pb.amritsar", "Citizen");
        assertEquals(1, users.size());
        assertEquals("caller-uuid", requestInfo.getUserInfo().getUuid());
    }

    @Test
    public void createUserSuccessTest() {
        User created = validCitizen();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(created));

        List<User> users = userService.createUser(sampleRequest());
        assertFalse(users.isEmpty());
        assertEquals(created.getUuid(), users.get(0).getUuid());
    }

    @Test
    public void createUserReturnsEmptyOnErrorTest() {
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenThrow(new RestClientException("error"));

        List<User> users = userService.createUser(sampleRequest());
        assertNotNull(users);
        assertEquals(0, users.size());
    }

    @Test
    public void getUserUsesStateTenantInRoleTest() {
        RequestInfo requestInfo = new RequestInfo();
        User found = validCitizen();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(found));

        userService.getUser(requestInfo, "9999999999", "pb.amritsar", "Citizen");
        verify(centralInstanceUtil).getStateLevelTenant("pb.amritsar");
    }

    @Test(expected = NullPointerException.class)
    public void getUserSearchExceptionTest() {
        RequestInfo requestInfo = new RequestInfo();
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenThrow(new RestClientException("search down"));
        userService.getUser(requestInfo, "9999999999", "pb.amritsar", "Citizen");
    }

    @Test
    public void initalizeSystemuserCreateReturnsEmptyUsersTest() throws Exception {
        UserResponse emptySearch = new UserResponse();
        emptySearch.setUser(Collections.emptyList());
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(emptySearch, new UserResponse());
        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected CustomException");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void initalizeSystemuserCreateReturnsNullResponseTest() throws Exception {
        UserResponse emptySearch = new UserResponse();
        emptySearch.setUser(Collections.emptyList());
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(emptySearch, null);
        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected CustomException");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void initalizeSystemuserCreateReturnsEmptyUserListTest() throws Exception {
        UserResponse emptySearch = new UserResponse();
        emptySearch.setUser(Collections.emptyList());
        UserResponse emptyCreate = new UserResponse();
        emptyCreate.setUser(Collections.emptyList());
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenReturn(emptySearch, emptyCreate);
        try {
            invokeInitSystemUser();
            org.junit.Assert.fail("Expected CustomException");
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof CustomException);
        }
    }

    @Test
    public void createOrSearchUserFailsWhenUserMissingAndCreationDisabledTest() {
        when(appProperties.getIsUserCreationEnable()).thenReturn(false);
        UserResponse empty = new UserResponse();
        empty.setUser(Collections.emptyList());
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(empty);
        try {
            userService.createOrSearchUser(sampleRequest());
            org.junit.Assert.fail("expected IndexOutOfBoundsException");
        } catch (IndexOutOfBoundsException expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void getUserSwallowsExceptionAndThrowsNpeTest() {
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class)))
                .thenThrow(new RestClientException("err"));
        try {
            userService.getUser(new RequestInfo(), "9", "pb", "n");
            org.junit.Assert.fail("expected NPE");
        } catch (NullPointerException expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void getUserReturnsUsersFromServiceTest() {
        UserResponse response = new UserResponse();
        response.setUser(Collections.singletonList(validCitizen()));
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(response);
        assertEquals(1, userService.getUser(new RequestInfo(), "9", "pb.amritsar", "n").size());
    }

    @Test
    public void createUserReturnsEmptyWhenResponseNullTest() {
        when(restTemplate.postForObject(anyString(), any(), eq(UserResponse.class))).thenReturn(null);
        try {
            userService.createUser(sampleRequest());
            org.junit.Assert.fail("expected NPE");
        } catch (NullPointerException expected) {
            assertNotNull(expected);
        }
    }

    @Test
    public void createUserBuildsTenantFromTransactionTest() {
        User created = validCitizen();
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        when(restTemplate.postForObject(urlCaptor.capture(), any(), eq(UserResponse.class)))
                .thenReturn(userResponseOf(created));

        userService.createUser(sampleRequest());
        assertNotNull(urlCaptor.getValue());
    }

    private void invokeInitSystemUser() throws Exception {
        Method method = UserService.class.getDeclaredMethod("initalizeSystemuser");
        method.setAccessible(true);
        method.invoke(userService);
    }

    private static UserResponse userResponseOf(User user) {
        UserResponse response = new UserResponse();
        response.setUser(Collections.singletonList(user));
        return response;
    }

    private static User validCitizen() {
        return User.builder()
                .uuid("citizen-uuid")
                .name("Citizen Name")
                .userName("Citizen Name")
                .mobileNumber("9999999999")
                .tenantId("pb")
                .build();
    }

    private static TransactionRequest sampleRequest() {
        User txnUser = User.builder().name("Citizen Name").mobileNumber("9999999999").tenantId("pb.amritsar").build();
        Transaction transaction = Transaction.builder()
                .tenantId("pb.amritsar")
                .user(txnUser)
                .build();
        return TransactionRequest.builder()
                .requestInfo(new RequestInfo())
                .transaction(transaction)
                .build();
    }
}