package org.upyog.sv.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.repository.ServiceRequestRepository;
import org.upyog.sv.util.UserUtil;
import org.upyog.sv.user.model.AddressResponse;
import digit.models.coremodels.user.AddressV2;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Unit tests for {@link UserIdentityResolutionService}.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

	@Mock
	private ServiceRequestRepository serviceRequestRepository;

	@Mock
	private StreetVendingConfiguration properties;

	@Mock
	private UserUtil userUtil;

	private ObjectMapper objectMapper;

	@InjectMocks
	private UserIdentityResolutionService service;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper();
		service = new UserIdentityResolutionService(serviceRequestRepository, userUtil, objectMapper, properties);
	}

	/** Verifies that missing user resolution throws {@code USER_UUID_REQUIRED} when auto-create is disabled. */
	@Test
	void resolveOrCreateUserUuid_missingUser_throwsException() {
		User input = User.builder().name("Different Name").mobileNumber("9999999999").build();

		CustomException ex = assertThrows(CustomException.class,
				() -> service.resolveOrCreateUserUuid(new RequestInfo(), null, input, "pg.citya", false));
		assertEquals(StreetVendingConstants.USER_UUID_REQUIRED, ex.getCode());
	}

	/** Verifies that a supplied {@code vendorUuid} not found in {@code egov-user} throws {@code USER_UUID_REQUIRED}. */
	@Test
	void resolveOrCreateUserUuid_suppliedUuidNotFound_throwsException() {
		when(properties.getUserHost()).thenReturn("http://localhost:8082");
		when(properties.getUserContextPath()).thenReturn("/user");
		when(properties.getUserSearchEndpoint()).thenReturn("/users/v2/_search");
		when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Map.of("user", List.of()));

		CustomException ex = assertThrows(CustomException.class,
				() -> service.resolveOrCreateUserUuid(new RequestInfo(), "unknown-uuid", null, "pg.citya", false));
		assertEquals(StreetVendingConstants.USER_UUID_REQUIRED, ex.getCode());
	}

	/** Verifies that a {@code DUPLICATE_ADDRESS} error falls back to searching and returning the existing address ID. */
	@Test
	void createAddress_duplicateAddress_returnsExistingId() {
		when(properties.getUserHost()).thenReturn("http://localhost:8082");
		when(properties.getUserAddressCreateEndpoint()).thenReturn("/user/address/_create");
		when(properties.getUserAddressSearchEndpoint()).thenReturn("/user/address/_search");

		AddressV2 target = AddressV2.builder().addressType("PERMANENT").pinCode("110002").tenantId("pg.citya").build();
		AddressV2 existing = AddressV2.builder().id(42L).addressType("PERMANENT").pinCode("110002").build();
		AddressResponse searchResponse = AddressResponse.builder().address(List.of(existing)).build();

		ServiceCallException dupEx = mock(ServiceCallException.class);
		when(dupEx.getMessage()).thenReturn("{\"Errors\":[{\"code\":\"DUPLICATE_ADDRESS\"}]}");

		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenThrow(dupEx)
				.thenReturn(objectMapper.convertValue(searchResponse, Map.class));

		Long id = service.createAddress(new RequestInfo(), "user-uuid", target);
		assertEquals(42L, id);
	}

	/** Verifies that non-duplicate {@link ServiceCallException} errors are rethrown as {@link CustomException}. */
	@Test
	void createAddress_otherServiceCallError_throwsException() {
		when(properties.getUserHost()).thenReturn("http://localhost:8082");
		when(properties.getUserAddressCreateEndpoint()).thenReturn("/user/address/_create");

		AddressV2 target = AddressV2.builder().addressType("PERMANENT").pinCode("110002").tenantId("pg.citya").build();
		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenThrow(new ServiceCallException("500 Internal Server Error"));

		assertThrows(CustomException.class,
				() -> service.createAddress(new RequestInfo(), "user-uuid", target));
	}

	/** Verifies that {@code DUPLICATE_ADDRESS} with no matching type/pincode throws {@link CustomException}. */
	@Test
	void createAddress_duplicateWithNoMatchingAddress_throwsException() {
		when(properties.getUserHost()).thenReturn("http://localhost:8082");
		when(properties.getUserAddressCreateEndpoint()).thenReturn("/user/address/_create");
		when(properties.getUserAddressSearchEndpoint()).thenReturn("/user/address/_search");

		AddressV2 target = AddressV2.builder().addressType("PERMANENT").pinCode("110002").tenantId("pg.citya").build();
		AddressV2 nonMatching = AddressV2.builder().id(99L).addressType("CORRESPONDENCE").pinCode("999999").build();
		AddressResponse searchResponse = AddressResponse.builder().address(List.of(nonMatching)).build();

		ServiceCallException dupEx = mock(ServiceCallException.class);
		when(dupEx.getMessage()).thenReturn("{\"Errors\":[{\"code\":\"DUPLICATE_ADDRESS\"}]}");

		when(serviceRequestRepository.fetchResult(any(), any()))
				.thenThrow(dupEx)
				.thenReturn(objectMapper.convertValue(searchResponse, Map.class));

		assertThrows(CustomException.class,
				() -> service.createAddress(new RequestInfo(), "user-uuid", target));
	}

	/**
	 * Verifies that {@code fetchAddressesByIds} does not send {@code status("ALL")}
	 * (which egov-user rejects/returns empty for), so egov-user defaults to {@code active}.
	 */
	@Test
	void fetchAddressesByIds_omitsStatusSoEgovUserDefaultsToActive_returnsAddress() {
		when(properties.getUserHost()).thenReturn("http://localhost:8082");
		when(properties.getUserAddressSearchEndpoint()).thenReturn("/user/address/_search");

		AddressV2 activeAddr = AddressV2.builder().id(101L).addressType("PERMANENT").pinCode("110001").build();
		AddressResponse activeResponse = AddressResponse.builder().address(List.of(activeAddr)).build();
		AddressResponse emptyResponse = AddressResponse.builder().address(List.of()).build();

		when(serviceRequestRepository.fetchResult(any(), any())).thenAnswer(invocation -> {
			Object req = invocation.getArgument(1);
			if (req instanceof org.upyog.sv.user.model.AddressSearchRequest searchReq) {
				if (searchReq.getStatus() == null || "active".equalsIgnoreCase(searchReq.getStatus())) {
					return objectMapper.convertValue(activeResponse, Map.class);
				}
			}
			return objectMapper.convertValue(emptyResponse, Map.class);
		});

		Map<Long, AddressV2> result = service.fetchAddressesByIds(new RequestInfo(), List.of(101L), "pg.citya");
		assertEquals(1, result.size());
		assertEquals("110001", result.get(101L).getPinCode());
	}
}
