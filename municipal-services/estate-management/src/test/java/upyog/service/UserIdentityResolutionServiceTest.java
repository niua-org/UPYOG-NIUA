package upyog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.ServiceRequestRepository;
import upyog.web.models.Allotment;
import upyog.web.models.ApplicantDetail;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserIdentityResolutionService} citizen/employee authorization and mobile resolution rules.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    private UserIdentityResolutionService service;

    @BeforeEach
    void setUp() {
        EstateConfiguration config = new EstateConfiguration();
        config.setStateLevelTenantId("pg");
        config.setUserHost("http://localhost:9598");
        config.setUserSearchEndpoint("/user/_search");
        config.setUserCreateEndpointV2("/user/users/_v2/_createnovalidate");
        config.setOnBehalfRoles(List.of("EST_CEMP", "SUPERUSER"));
        service = new UserIdentityResolutionService(
                config, serviceRequestRepository, new ObjectMapper());
    }

    @Test
    void resolveAndAuthorize_citizenBlankUuid_throwsInvalidUserUuid() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("  ").type("CITIZEN").build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.INVALID_USER_UUID);
    }

    @Test
    void resolveAndAuthorize_citizenSpoofingAnotherUserUuid_throwsUnauthorizedUserUuid() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setUserUuid("citizen-2");

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_USER_UUID);
    }

    @Test
    void resolveAndAuthorize_employeeWithoutOnBehalfRole_throwsUnauthorizedRole() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EMPLOYEE").build())).build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_ROLE);
    }

    @Test
    void resolveAndAuthorize_multipleUsersForMobile_throwsMultipleUsersFound() {
        RequestInfo req = employeeRequest();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAlloteeName("Alice");
        allotment.setMobileNo("9999999999");

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of(
                        Map.of("uuid", "u1", "name", "Alice"),
                        Map.of("uuid", "u2", "name", "Alice"))));

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.MULTIPLE_USERS_FOUND);
    }

    @Test
    void resolveAndAuthorize_nameMismatch_throwsUserNameMismatch() {
        RequestInfo req = employeeRequest();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAlloteeName("Alice");
        allotment.setMobileNo("9999999999");

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of(
                        Map.of("uuid", "u1", "name", "Bob"))));

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.USER_NAME_MISMATCH);

        org.mockito.ArgumentCaptor<upyog.web.models.user.UserSearchRequestV2> searchCaptor =
                org.mockito.ArgumentCaptor.forClass(upyog.web.models.user.UserSearchRequestV2.class);
        org.mockito.Mockito.verify(serviceRequestRepository, org.mockito.Mockito.times(1))
                .fetchResult(any(StringBuilder.class), searchCaptor.capture());
        assertThat(searchCaptor.getValue().getName()).isNull();
    }

    @Test
    void resolveAndAuthorize_normalizedNameMatch_resolvesUuid() {
        RequestInfo req = employeeRequest();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAlloteeName("  alice   smith ");
        allotment.setMobileNo("9999999999");

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of(
                        Map.of("uuid", "u1", "name", "Alice Smith"))));

        service.resolveAndAuthorize(req, allotment);

        assertThat(allotment.getUserUuid()).isEqualTo("u1");
    }

    @Test
    void fetchUserByUuid_whenMissing_throwsUserNotFound() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of()));

        assertThatThrownBy(() -> service.fetchUserByUuid(employeeRequest(), "missing-uuid"))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.USER_NOT_FOUND);
    }

    @Test
    void resolveAndAuthorize_explicitUuidOfEmployeeOrInactive_throwsInvalidUserUuid() {
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setUserUuid("emp-target");

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of(
                        Map.of("uuid", "emp-target", "type", "EMPLOYEE", "active", true))));

        assertThatThrownBy(() -> service.resolveAndAuthorize(employeeRequest(), allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.INVALID_USER_UUID);
    }

    @Test
    void resolveAndAuthorize_citizenWithAnotherPersonsMobile_throwsInvalidApplicant() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN").build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setMobileNo("8888888888");

        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Map.of("user", List.of(
                        Map.of("uuid", "cit-1", "name", "Ramesh", "mobileNumber", "9999999999",
                                "type", "CITIZEN", "active", true))));

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.INVALID_APPLICANT);
    }

    @Test
    void resolveAndAuthorize_crossTenantEmployee_throwsUnauthorizedRole() {
        RequestInfo req = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.cityb").build())).build())
                .build();
        Allotment allotment = new Allotment();
        allotment.setTenantId("pg.citya");
        allotment.setAlloteeName("Arjun Kapoor");
        allotment.setMobileNo("9999999999");

        assertThatThrownBy(() -> service.resolveAndAuthorize(req, allotment))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.UNAUTHORIZED_ROLE);
    }

    private RequestInfo employeeRequest() {
        return RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(List.of(Role.builder().code("EST_CEMP").tenantId("pg.citya").build())).build())
                .build();
    }
}
