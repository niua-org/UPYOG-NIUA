package org.upyog.adv.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.UserDetailResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.repository.ServiceRequestRepository;
import org.upyog.adv.user.model.AddressResponse;
import digit.models.coremodels.user.AddressV2;
import org.upyog.adv.util.UserUtil;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserIdentityResolutionService}.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private UserUtil userUtil;

    private ObjectMapper objectMapper;
    private BookingConfiguration properties;
    private UserIdentityResolutionService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        properties = new BookingConfiguration();
        properties.setUserHost("http://egov-user:8080/");
        properties.setUserContextPath("user/users/");
        properties.setUserSearchEndpoint("user/_search");
        properties.setUserCreateEndpoint("_createnovalidate");
        properties.setAddressCreateEndpoint("user/address/_create");
        properties.setAddressSearchEndpoint("user/address/_search");

        service = new UserIdentityResolutionService(serviceRequestRepository, userUtil, objectMapper, properties);
    }

    /** Verifies an existing {@code userUuid} is returned without calling {@code egov-user}. */
    @Test
    void resolveOrCreateUserUuid_existingUuid_returnsImmediately() {
        String result = service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), "usr-123", null, "pg.citya", false);

        assertThat(result).isEqualTo("usr-123");
        verifyNoInteractions(userUtil, serviceRequestRepository);
    }

    /** Verifies missing {@code userUuid} throws {@code USER_UUID_REQUIRED} when auto-create is disabled. */
    @Test
    void resolveOrCreateUserUuid_missingUuidAndFlagFalse_throwsException() {
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();

        assertThatThrownBy(() -> service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, "pg.citya", false))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo("USER_UUID_REQUIRED");
    }

    /** Verifies missing {@code userUuid} triggers {@code _createnovalidate} when auto-create is enabled. */
    @Test
    void resolveOrCreateUserUuid_missingUuidAndFlagTrue_createsUserWhenNotFound() {
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();
        User created = User.builder().uuid("new-uuid-1").mobileNumber("9876543210").name("Alice").build();

        when(userUtil.userCall(any(), any()))
                .thenReturn(new UserDetailResponse(null, Collections.emptyList()))
                .thenReturn(new UserDetailResponse(null, List.of(created)));

        String result = service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, "pg.citya", true);

        assertThat(result).isEqualTo("new-uuid-1");
    }

    /** Verifies missing {@code addressId} throws {@code ADDRESS_ID_REQUIRED} when auto-create is disabled. */
    @Test
    void resolveOrCreateAddressId_missingIdAndFlagFalse_throwsException() {
        AddressV2 input = AddressV2.builder().city("Amritsar").build();

        assertThatThrownBy(() -> service.resolveOrCreateAddressId(
                RequestInfo.builder().build(), null, "usr-123", input, "pg.citya", false))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo("ADDRESS_ID_REQUIRED");
    }

    /** Verifies missing {@code addressId} triggers {@code /address/_create} when auto-create is enabled. */
    @Test
    void resolveOrCreateAddressId_missingIdAndFlagTrue_createsAddress() {
        AddressV2 input = AddressV2.builder().city("Amritsar").pinCode("143001").build();
        AddressResponse response = AddressResponse.builder()
                .address(List.of(AddressV2.builder().id(501L).city("Amritsar").build()))
                .build();

        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(objectMapper.convertValue(response, Map.class));

        Long result = service.resolveOrCreateAddressId(
                RequestInfo.builder().build(), null, "usr-123", input, "pg.citya", true);

        assertThat(result).isEqualTo(501L);
    }

    /** Verifies {@code fetchAddressById} returns the matched address including historical inactive records. */
    @Test
    void fetchAddressById_returnsMatchedAddress() {
        AddressResponse response = AddressResponse.builder()
                .address(List.of(AddressV2.builder().id(501L).city("Amritsar").status("inactive").build()))
                .build();

        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(objectMapper.convertValue(response, Map.class));

        AddressV2 result = service.fetchAddressById(RequestInfo.builder().build(), 501L);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(501L);
        assertThat(result.getStatus()).isEqualTo("inactive");
    }
}
