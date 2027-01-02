package org.egov.pg.service;

import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.Transaction;
import org.egov.pg.web.models.TransactionRequest;
import org.egov.pg.web.models.User;
import org.egov.pg.web.models.UserResponse;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.util.Objects.isNull;
import static org.springframework.util.StringUtils.hasText;

@Service
@Slf4j
public class UserService {

    private static final String REQUEST_INFO_KEY = "RequestInfo";
    private static final String TENANT_ID_KEY = "tenantId";
    private static final String USER_KEY = "user";
    private static final String CITIZEN_USER_TYPE = "CITIZEN";

    private final RestTemplate restTemplate;
    private final AppProperties appProperties;
    private final MultiStateInstanceUtil centralInstanceUtil;

    private String internalMicroserviceRoleUuid;
    private Long internalMicroserviceRoleUserid;

    public UserService(RestTemplate restTemplate, AppProperties appProperties, MultiStateInstanceUtil centralInstanceUtil) {
        this.restTemplate = restTemplate;
        this.appProperties = appProperties;
        this.centralInstanceUtil = centralInstanceUtil;
    }

    @PostConstruct
    void initalizeSystemuser() {
        RequestInfo requestInfo = new RequestInfo();
        StringBuilder uri = new StringBuilder();
        UserResponse userResponse;
        uri.append(appProperties.getUserServiceHost()).append(appProperties.getUserServiceSearchPath());
        Map<String, Object> userSearchRequest = new HashMap<>();
        userSearchRequest.put(REQUEST_INFO_KEY, requestInfo);
        userSearchRequest.put(TENANT_ID_KEY, appProperties.getStateLevelTenantId());
        userSearchRequest.put("roleCodes", Collections.singletonList(appProperties.getInternalMicroserviceRoleCode()));
        try {
            userResponse = restTemplate.postForObject(uri.toString(), userSearchRequest, UserResponse.class);
            if (userResponse != null && userResponse.getUser().isEmpty()) {
                createInternalMicroserviceUser(requestInfo);
            } else if (userResponse != null) {
                internalMicroserviceRoleUuid = userResponse.getUser().get(0).getUuid();
                internalMicroserviceRoleUserid = userResponse.getUser().get(0).getId();
            }

        } catch (Exception e) {
            throw new CustomException("EG_USER_SEARCH_ERROR", "Service returned null while fetching user");
        }

    }

    private void createInternalMicroserviceUser(RequestInfo requestInfo) {
        Map<String, Object> userCreateRequest = new HashMap<>();
        UserResponse userResponse;
        Role role = Role.builder()
                .name(appProperties.getInternalMicroserviceRoleName()).code(appProperties.getInternalMicroserviceRoleCode())
                .tenantId(appProperties.getStateLevelTenantId()).build();
        org.egov.common.contract.request.User user = org.egov.common.contract.request.User.builder()
                .userName(appProperties.getInternalMicroserviceUserUsername())
                .name(appProperties.getInternalMicroserviceUserName()).mobileNumber(appProperties.getInternalMicroserviceUserMobilenumber())
                .type(appProperties.getInternalMicroserviceUserType()).tenantId(appProperties.getStateLevelTenantId())
                .roles(Collections.singletonList(role)).build();

        userCreateRequest.put(REQUEST_INFO_KEY, requestInfo);
        userCreateRequest.put(USER_KEY, user);

        StringBuilder uri = new StringBuilder();
        uri.append(appProperties.getUserServiceHost()).append(appProperties.getUserServiceCreatePath());

        try {
            userResponse = restTemplate.postForObject(uri.toString(), userCreateRequest, UserResponse.class);
        } catch (Exception e) {
            throw new CustomException("EG_USER_CREATE_ERROR", "Service throws error while creating user");
        }

        if (userResponse != null && !userResponse.getUser().isEmpty()) {
            internalMicroserviceRoleUuid = userResponse.getUser().get(0).getUuid();
            internalMicroserviceRoleUserid = userResponse.getUser().get(0).getId();
        } else {
            throw new CustomException("EG_USER_CREATE_ERROR", "Service throws error while creating user");
        }

    }


    public User createOrSearchUser(TransactionRequest transactionRequest) {
        Transaction transaction = transactionRequest.getTransaction();
        List<User> userList = getUser(transactionRequest.getRequestInfo(), transaction.getUser().getMobileNumber(),
                transaction.getUser().getTenantId(), transaction.getUser().getName());
        if (CollectionUtils.isEmpty(userList) && Boolean.TRUE.equals(appProperties.getIsUserCreationEnable())) {
            userList = createUser(transactionRequest);
        }

        User user = userList.get(0);
        if (isNull(user) || isNull(user.getUuid()) || !hasText(user.getName()) || isNull(user.getUserName()) ||
                isNull(user.getTenantId()) || isNull(user.getMobileNumber())) {
            throw new CustomException("INVALID_USER_DETAILS", "User UUID, Name, Username, Mobile Number and Tenant Id are " +
                    "mandatory");
        }

        return user;
    }


    /**
     * Fetched user based on phone number and name.
     * Note: Currently all CITIZEN are state-level and hence the phone no (which is set as username) is unique across state.
     */
    public List<User> getUser(RequestInfo requestInfo, String phoneNo, String tenantId, String name) {
        Map<String, Object> request = new HashMap<>();
        org.egov.common.contract.request.User userInfoCopy = requestInfo.getUserInfo();

        Role role = Role.builder()
                .name(appProperties.getInternalMicroserviceRoleName()).code(appProperties.getInternalMicroserviceRoleCode())
                .tenantId(centralInstanceUtil.getStateLevelTenant(tenantId)).build();

        org.egov.common.contract.request.User userInfo = org.egov.common.contract.request.User.builder()
                .uuid(internalMicroserviceRoleUuid)
                .type(appProperties.getInternalMicroserviceUserType())
                .roles(Collections.singletonList(role)).id(internalMicroserviceRoleUserid).build();

        requestInfo.setUserInfo(userInfo);

        UserResponse userResponse = null;
        request.put(REQUEST_INFO_KEY, requestInfo);
        request.put("name", name);
        request.put("mobileNumber", phoneNo);
        request.put("type", CITIZEN_USER_TYPE);
        request.put("tenantid", tenantId.split("\\.")[0]);
        StringBuilder url = new StringBuilder();
        url.append(appProperties.getUserServiceHost()).append(appProperties.getUserServiceSearchPath());
        try {
            userResponse = restTemplate.postForObject(url.toString(), request, UserResponse.class);
        } catch (Exception e) {
            log.error("Exception while fetching user: ", e);
        }

        requestInfo.setUserInfo(userInfoCopy);
        return userResponse.getUser();

    }

    public List<User> createUser(TransactionRequest transactionRequest) {
        RequestInfo requestInfo = transactionRequest.getRequestInfo();
        Transaction transaction = transactionRequest.getTransaction();
        Map<String, Object> request = new HashMap<>();
        Map<String, Object> user = new HashMap<>();
        Map<String, Object> role = new HashMap<>();
        List<Map<String, Object>> roles = new ArrayList<>();
        role.put("code", CITIZEN_USER_TYPE);
        role.put("name", "Citizen");
        role.put(TENANT_ID_KEY, transaction.getTenantId().split("\\.")[0]);
        roles.add(role);

        user.put("name", transaction.getUser().getName());
        user.put("mobileNumber", transaction.getUser().getMobileNumber());
        user.put("userName", transaction.getUser().getName());
        user.put("active", true);
        user.put("type", CITIZEN_USER_TYPE);
        user.put(TENANT_ID_KEY, transaction.getTenantId().split("\\.")[0]);
        user.put("roles", roles);

        request.put(REQUEST_INFO_KEY, requestInfo);
        request.put(USER_KEY, user);

        UserResponse response;
        StringBuilder url = new StringBuilder();
        url.append(appProperties.getUserServiceHost()).append(appProperties.getUserServiceCreatePath());
        try {
            response = restTemplate.postForObject(url.toString(), request, UserResponse.class);
        } catch (Exception e) {
            log.error("Exception while creating user: ", e);
            return Collections.emptyList();
        }

        return response.getUser();
    }
}