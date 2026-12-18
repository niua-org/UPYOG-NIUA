package org.egov.tenant.domain.model;

import org.egov.tenant.domain.exception.InvalidTenantDetailsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantValidationCoverageTest {

    @Mock
    private City city;

    @Test
    void validationHelpers_coverLengthAndPresenceChecks() {
        when(city.isValid()).thenReturn(true);
        Tenant tenant = validTenantBuilder(city).contactNumber("1234567890123456").build();

        assertThat(tenant.isNameAbsent()).isFalse();
        assertThat(tenant.isContactNumberInvalidLength()).isFalse();
        assertThat(tenant.isHelpLineNumberInvalidLength()).isFalse();
        assertThat(validTenantBuilder(city).contactNumber(null).build().isContactNumberInvalidLength()).isFalse();
        assertThat(validTenantBuilder(city).helpLineNumber(null).build().isHelpLineNumberInvalidLength()).isFalse();

        Tenant longContact = validTenantBuilder(city).contactNumber("012345678901234567").build();
        assertThat(longContact.isContactNumberInvalidLength()).isTrue();

        Tenant longHelpLine = validTenantBuilder(city).helpLineNumber("012345678901234567").build();
        assertThat(longHelpLine.isHelpLineNumberInvalidLength()).isTrue();

        Tenant valid = validTenantBuilder(city).build();
        assertThatCode(valid::validate).doesNotThrowAnyException();
    }

    @Test
    void codeLength_whenWithinLimit_isValid() {
        City validCity = City.builder().name("n").ulbGrade("g").build();
        Tenant tenant = validTenantBuilder(validCity).code("short").build();
        assertThat(tenant.isCodeOfInvalidLength()).isFalse();
    }

    @Test
    void validate_whenNameMissing_throws() {
        when(city.isValid()).thenReturn(true);
        Tenant tenant = validTenantBuilder(city).name(null).build();
        assertThat(tenant.isNameAbsent()).isTrue();
        assertThatThrownBy(tenant::validate).isInstanceOf(InvalidTenantDetailsException.class);
    }

  private static Tenant.TenantBuilder validTenantBuilder(City city) {
    return Tenant.builder()
        .code("pb.test")
        .name("Test")
        .logoId("logo")
        .imageId("image")
        .type("CITY")
        .city(city)
        .contactNumber("1")
        .helpLineNumber("1");
  }
}