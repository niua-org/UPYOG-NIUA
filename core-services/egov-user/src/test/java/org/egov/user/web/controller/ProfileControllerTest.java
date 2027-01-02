package org.egov.user.web.controller;

import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.User;
import org.egov.user.domain.service.profile.ProfileService;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.web.contract.profile.ProfileCreateRequest;
import org.egov.user.web.contract.profile.ProfileIncludeEntity;
import org.egov.user.web.contract.profile.ProfileInitRequest;
import org.egov.user.web.contract.profile.ProfileSearchRequest;
import org.egov.user.web.contract.profile.ProfileUpdateRequest;
import org.egov.user.web.contract.profile.AadhaarSearchRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTest {

    @Mock
    private ProfileService profileService;

    private ProfileController controller;

    @BeforeEach
    void setUp() {
        controller = new ProfileController(profileService);
    }

    @Test
    void createProfile_delegatesToProfileService() {
        ProfileCreateRequest request = new ProfileCreateRequest();
        request.setMobileNumber("9876543210");
        request.setTenantId("pb");
        User created = User.builder().uuid("uuid-1").mobileNumber("9876543210").build();
        when(profileService.createProfile(request)).thenReturn(created);

        ResponseEntity<?> response = controller.createProfile(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
    }

    @Test
    void initProfile_delegatesToProfileService() {
        ProfileInitRequest request = new ProfileInitRequest();
        request.setMobileNumber("9876543210");
        request.setTenantId("pb");
        User initialized = User.builder().uuid("uuid-2").build();
        when(profileService.initProfile(request)).thenReturn(initialized);

        ResponseEntity<?> response = controller.initProfile(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void updateProfile_passesInterServiceFlag() {
        ProfileUpdateRequest request = new ProfileUpdateRequest();
        User updated = User.builder().uuid("uuid-3").build();
        when(profileService.updateProfile(eq(request), eq(true))).thenReturn(updated);
        HttpHeaders headers = new HttpHeaders();
        headers.add("x-pass-through-gateway", "false");

        ResponseEntity<?> response = controller.updateProfile(request, headers);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void searchProfile_defaultsActiveFlagAndBuildsResponse() {
        ProfileSearchRequest request = new ProfileSearchRequest();
        request.setTenantId("pb");
        when(profileService.resolveIncludes(any())).thenReturn(Set.of(ProfileIncludeEntity.PROFILE));
        when(profileService.searchProfile(any(), any(), anyList(), anyBoolean()))
                .thenReturn(List.of(User.builder().uuid("uuid-4").build()));

        ResponseEntity<?> response = controller.searchProfile(request, new HttpHeaders());

        assertThat(request.getActive()).isTrue();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void searchByAadhaar_withoutInterServiceHeader_throwsCustomException() {
        AadhaarSearchRequest request = new AadhaarSearchRequest();
        request.setTenantId("pb");
        request.setAadhaarNumber("123412341234");
        HttpHeaders headers = new HttpHeaders();
        headers.add("x-pass-through-gateway", "true");

        assertThatThrownBy(() -> controller.searchByAadhaar(request, headers))
                .isInstanceOfSatisfying(CustomException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(UserConstants.ERROR_UNAUTHORIZED_ACCESS));
    }

    @Test
    void searchByAadhaar_interServiceCall_returnsProfiles() {
        AadhaarSearchRequest request = new AadhaarSearchRequest();
        request.setTenantId("pb");
        request.setAadhaarNumber("123412341234");
        when(profileService.searchProfileByAadhaar(request))
                .thenReturn(Collections.singletonList(User.builder().uuid("uuid-5").build()));
        HttpHeaders headers = new HttpHeaders();

        ResponseEntity<?> response = controller.searchByAadhaar(request, headers);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}