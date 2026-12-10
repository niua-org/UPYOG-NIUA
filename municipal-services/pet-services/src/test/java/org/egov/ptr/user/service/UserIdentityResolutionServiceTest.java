package org.egov.ptr.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.repository.ServiceRequestRepository;
import org.egov.ptr.user.model.AddressResponse;
import org.egov.ptr.user.model.AddressV2;
import org.egov.ptr.user.model.CitizenSearchResponse;
import org.egov.ptr.user.model.CitizenUser;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Unit tests for citizen resolution against egov-user.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

	@Mock
	private ServiceRequestRepository serviceRequestRepository;

	private ObjectMapper objectMapper;
	private UserIdentityResolutionService service;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper();
		PetConfiguration config = PetConfiguration.builder().userHost("http://egov-user:8080/")
				.userContextPath("user/users/").userSearchEndpoint("user/_search").userCreateEndpoint("v2/_create")
				.userAddressCreateEndpoint("user/address/_create").userAddressSearchEndpoint("user/address/_search")
				.build();
		service = new UserIdentityResolutionService(serviceRequestRepository, objectMapper, config);
	}

	private Optional<Object> users(CitizenUser... users) {
		return Optional.of(objectMapper.convertValue(new CitizenSearchResponse(List.of(users)), Map.class));
	}

	/** Existing mobile and the same normalized name reuse that citizen. */
	@Test
	void resolveOrCreateUserUuid_matchingName_reusesUser() {
		CitizenUser existing = CitizenUser.builder().uuid("user-1").name("Alice  Kumar").tenantId("pg").build();
		User input = User.builder().mobileNumber("9876543210").name("alice kumar").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(existing));

		String result = service.resolveOrCreateUserUuid(RequestInfo.builder().build(), null, input, null, "pg.citya",
				true);

		assertThat(result).isEqualTo("user-1");
		verify(serviceRequestRepository, times(1)).fetchResult(any(), any());
	}

	/** Mobile match with a different name is a conflict and does not create another user. */
	@Test
	void resolveOrCreateUserUuid_nameMismatch_throwsAndDoesNotCreate() {
		CitizenUser existing = CitizenUser.builder().uuid("user-1").name("Bob").tenantId("pg").build();
		User input = User.builder().mobileNumber("9876543210").name("Alice").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(existing));

		assertThatThrownBy(() -> service.resolveOrCreateUserUuid(RequestInfo.builder().build(), null, input, null,
				"pg.citya", true)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.USER_IDENTITY_CONFLICT);
		verify(serviceRequestRepository, times(1)).fetchResult(any(), any());
	}

	/** A blank requested name is a conflict, not a reuse. */
	@Test
	void resolveOrCreateUserUuid_blankName_isConflict() {
		CitizenUser existing = CitizenUser.builder().uuid("user-1").name("Alice").tenantId("pg").build();
		User input = User.builder().mobileNumber("9876543210").name("  ").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(existing));

		assertThatThrownBy(() -> service.resolveOrCreateUserUuid(RequestInfo.builder().build(), null, input, null,
				"pg.citya", true)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.USER_IDENTITY_CONFLICT);
	}

	/** A matching name in another state tenant is not reused. */
	@Test
	void resolveOrCreateUserUuid_tenantMismatch_throws() {
		CitizenUser existing = CitizenUser.builder().uuid("user-1").name("Alice").tenantId("hr").build();
		User input = User.builder().mobileNumber("9876543210").name("Alice").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(existing));

		assertThatThrownBy(() -> service.resolveOrCreateUserUuid(RequestInfo.builder().build(), null, input, null,
				"pg.citya", true)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.USER_TENANT_MISMATCH);
	}

	/** A new mobile number creates the citizen when auto-create is enabled. */
	@Test
	void resolveOrCreateUserUuid_notFound_createsUser() {
		User input = User.builder().mobileNumber("9876543210").name("Alice").build();
		CitizenUser created = CitizenUser.builder().uuid("new-uuid").name("Alice").build();
		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenReturn(Optional.of(objectMapper.convertValue(new CitizenSearchResponse(Collections.emptyList()), Map.class)))
				.thenReturn(users(created));

		String result = service.resolveOrCreateUserUuid(RequestInfo.builder().build(), null, input, null, "pg.citya",
				true);

		assertThat(result).isEqualTo("new-uuid");
		verify(serviceRequestRepository, times(2)).fetchResult(any(), any());
	}

	/** A client-supplied uuid that is not the resolved citizen is rejected. */
	@Test
	void resolveOrCreateUserUuid_suppliedUuidMismatch_throws() {
		CitizenUser existing = CitizenUser.builder().uuid("user-1").name("Alice").tenantId("pg").build();
		User input = User.builder().mobileNumber("9876543210").name("Alice").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(existing));

		assertThatThrownBy(() -> service.resolveOrCreateUserUuid(RequestInfo.builder().build(), "someone-else", input,
				null, "pg.citya", true)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.INVALID_USER_UUID);
	}

	/** An address id that is not among the citizen's addresses is rejected. */
	@Test
	void resolveOrCreateAddressId_foreignId_throwsInvalidAddressId() {
		AddressResponse response = AddressResponse.builder().address(List.of(AddressV2.builder().id(7L).build()))
				.build();
		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenReturn(Optional.of(objectMapper.convertValue(response, Map.class)));

		assertThatThrownBy(() -> service.resolveOrCreateAddressId(RequestInfo.builder().build(), 99L, "user-1", null,
				"pg.citya", true)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.INVALID_ADDRESS_ID);
	}

	/** Missing address id creates the address when auto-create is enabled. */
	@Test
	void resolveOrCreateAddressId_createsAddress() {
		AddressV2 input = AddressV2.builder().city("Amritsar").pinCode("143001").build();
		AddressResponse response = AddressResponse.builder()
				.address(List.of(AddressV2.builder().id(501L).city("Amritsar").build())).build();
		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenReturn(Optional.of(objectMapper.convertValue(response, Map.class)));

		Long result = service.resolveOrCreateAddressId(RequestInfo.builder().build(), null, "user-1", input,
				"pg.citya", true);

		assertThat(result).isEqualTo(501L);
	}

	/** Distinct citizens are loaded with a single user search. */
	@Test
	void fetchUsersMap_oneSearchForManyUuids() {
		CitizenUser first = CitizenUser.builder().uuid("user-1").name("Alice").build();
		CitizenUser second = CitizenUser.builder().uuid("user-2").name("Bob").build();
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(users(first, second));

		Map<String, CitizenUser> result = service.fetchUsersMap(RequestInfo.builder().build(),
				List.of("user-1", "user-2", "user-1"));

		assertThat(result).containsKeys("user-1", "user-2");
		verify(serviceRequestRepository, times(1)).fetchResult(any(), any());
	}
}
