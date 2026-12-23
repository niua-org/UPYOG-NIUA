package org.egov.user.domain.service.utils;

import org.egov.user.domain.model.enums.UserType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class UserUtilsTest {

    private final UserUtils userUtils = new UserUtils();

    @Test
    void getStateLevelTenantForCitizen_cityTenant_returnsStatePrefix() {
        String result = userUtils.getStateLevelTenantForCitizen("pb.amritsar", UserType.CITIZEN);

        assertThat(result).isEqualTo("pb");
    }

    @Test
    void getStateLevelTenantForCitizen_employee_returnsOriginalTenant() {
        String result = userUtils.getStateLevelTenantForCitizen("pb.amritsar", UserType.EMPLOYEE);

        assertThat(result).isEqualTo("pb.amritsar");
    }

    @Test
    void getStateLevelTenantForCitizen_nullTenant_returnsNull() {
        assertThat(userUtils.getStateLevelTenantForCitizen(null, UserType.CITIZEN)).isNull();
    }
}