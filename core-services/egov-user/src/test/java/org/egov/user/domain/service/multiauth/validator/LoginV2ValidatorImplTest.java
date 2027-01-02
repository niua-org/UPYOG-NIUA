package org.egov.user.domain.service.multiauth.validator;

import org.egov.tracer.model.CustomException;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class LoginV2ValidatorImplTest {

    private final LoginV2ValidatorImpl validator = new LoginV2ValidatorImpl();

    @Test
    void validate_nullRequest_throwsCustomException() {
        assertThatThrownBy(() -> validator.validate(null))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_missingTenantId_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .otp("123456")
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_missingOtp_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_invalidMobileFormat_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .mobileNumber("12345")
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_mobileAuthWithoutMobile_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.MOBILE_NUMBER)
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_aadhaarAuthWithoutIdentifier_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.AADHAAR_NUMBER)
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_familyIdAuthWithoutFamilyId_throwsCustomException() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.FAMILY_ID)
                .build();

        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validate_validMobileOtpRequest_passes() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.MOBILE_NUMBER)
                .mobileNumber("9876543210")
                .build();

        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
    }

    @Test
    void validate_aadhaarWithTxnId_passes() {
        LoginV2Request request = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.AADHAAR_NUMBER)
                .txnId("txn-abc")
                .build();

        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
    }
}