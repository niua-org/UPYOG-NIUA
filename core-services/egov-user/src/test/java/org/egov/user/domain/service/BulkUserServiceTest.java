package org.egov.user.domain.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserUtils;
import org.egov.user.persistence.repository.BulkUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BulkUserServiceTest {

    @Mock
    private BulkUserRepository bulkUserRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EncryptionDecryptionUtil encryptionDecryptionUtil;
    @Mock
    private MultiStateInstanceUtil multiStateInstanceUtil;
    @Mock
    private UserUtils userUtils;

    private ExecutorService bcryptPool;
    private BulkUserService bulkUserService;

    @BeforeEach
    void setUp() {
        bcryptPool = Executors.newFixedThreadPool(2);
        bulkUserService = new BulkUserService(
                bulkUserRepository, passwordEncoder, encryptionDecryptionUtil,
                multiStateInstanceUtil, userUtils, bcryptPool);
        ReflectionTestUtils.setField(bulkUserService, "maxBulkSize", 100);
        ReflectionTestUtils.setField(bulkUserService, "defaultPasswordExpiryInDays", 90);
        when(multiStateInstanceUtil.getStateLevelTenant("pb.amritsar")).thenReturn("pb");
        when(userUtils.getStateLevelTenantForCitizen(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.encryptObject(anyList(), eq("User"), eq(User.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.decryptObject(anyList(), eq("UserSelf"), eq(User.class), any()))
                .thenAnswer(inv -> {
                    List<User> survivors = new ArrayList<>(inv.getArgument(0));
                    survivors.forEach(u -> {
                        u.setId(1L);
                        u.setUuid("uuid-" + u.getUsername());
                    });
                    return survivors;
                });
        when(passwordEncoder.encode(any())).thenReturn("bcrypt-hash");
    }

    @AfterEach
    void tearDown() {
        bcryptPool.shutdownNow();
    }

    @Test
    void createUsersBulk_emptyInput_returnsEmptyResult() {
        BulkUserService.Result result = bulkUserService.createUsersBulk(Collections.emptyList(), null);

        assertThat(result.users).isEmpty();
        assertThat(result.errors).isEmpty();
    }

    @Test
    void createUsersBulk_exceedsMaxSize_throwsCustomException() {
        ReflectionTestUtils.setField(bulkUserService, "maxBulkSize", 1);
        List<User> users = List.of(sampleUser("u1"), sampleUser("u2"));

        RequestInfo requestInfo = requestInfo();
        assertThatThrownBy(() -> bulkUserService.createUsersBulk(users, requestInfo))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void createUsersBulk_success_persistsAndDecrypts() {
        User incoming = sampleUser("mobile1");
        when(bulkUserRepository.findExistingUsernames(anyList(), eq("pb"))).thenReturn(Collections.emptySet());

        BulkUserService.Result result = bulkUserService.createUsersBulk(
                List.of(incoming), requestInfo());

        verify(bulkUserRepository).createBulk(anyList());
        assertThat(result.errors).isEmpty();
        assertThat(result.users).anyMatch(u -> u.getId() != null && "mobile1".equals(u.getUsername()));
    }

    @Test
    void createUsersBulk_dbDuplicate_returnsErrorEntry() {
        User incoming = sampleUser("dup-user");
        when(bulkUserRepository.findExistingUsernames(anyList(), eq("pb")))
                .thenReturn(Set.of("dup-user"));

        BulkUserService.Result result = bulkUserService.createUsersBulk(List.of(incoming), requestInfo());

        assertThat(result.errors).hasSize(1);
        assertThat(result.errors.get(0))
                .containsEntry("code", "EGOV_USER_V2_BULK_USERNAME_ALREADY_EXISTS_IN_DB");
        verify(bulkUserRepository).createBulk(org.mockito.ArgumentMatchers.argThat(List::isEmpty));
    }

    private RequestInfo requestInfo() {
        return RequestInfo.builder()
                .userInfo(org.egov.common.contract.request.User.builder().id(1L).uuid("actor").build())
                .build();
    }

    private User sampleUser(String username) {
        return User.builder()
                .username(username)
                .name("Name")
                .mobileNumber("9876543210")
                .tenantId("pb.amritsar")
                .type(UserType.CITIZEN)
                .roles(Set.of(Role.builder().code("CITIZEN").build()))
                .build();
    }
}