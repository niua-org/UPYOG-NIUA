package org.egov.user.domain.service.profile.validator;

import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.profile.ProfileInitRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileValidatorImplUnitTest {

    @Mock
    private UserRepository userRepository;

    @Test
    void validateInit_nullRequest_throwsCustomException() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);

        assertThatThrownBy(() -> validator.validateInit(null))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validateInit_missingTenant_throwsCustomException() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);
        ProfileInitRequest request = new ProfileInitRequest();

        assertThatThrownBy(() -> validator.validateInit(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validateInit_validMobileAndTenant_passes() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);
        ProfileInitRequest request = new ProfileInitRequest();
        request.setTenantId("pb");
        request.setMobileNumber("9876543210");

        assertThatCode(() -> validator.validateInit(request)).doesNotThrowAnyException();
    }

    @Test
    void isCallerCitizen_nullCaller_returnsFalse() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);

        assertThat(validator.isCallerCitizen(null)).isFalse();
    }

    @Test
    void isCallerCitizen_tokenTypeFallback_checksRequestType() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);
        User caller = User.builder().type(UserType.CITIZEN.name()).build();

        assertThat(validator.isCallerCitizen(caller)).isTrue();
    }

    @Test
    void isCallerCitizen_dbLookupByUuid_returnsCitizen() {
        ProfileValidatorImpl validator = new ProfileValidatorImpl(userRepository);
        when(userRepository.findAll(any())).thenReturn(java.util.List.of(
                org.egov.user.domain.model.User.builder().type(UserType.CITIZEN).build()));
        User caller = User.builder().uuid("uuid-citizen").build();

        assertThat(validator.isCallerCitizen(caller)).isTrue();
    }
}