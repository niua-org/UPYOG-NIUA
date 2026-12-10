package org.egov.ptr.user.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.repository.ServiceRequestRepository;
import org.egov.ptr.user.model.AddressRequest;
import org.egov.ptr.user.model.AddressResponse;
import org.egov.ptr.user.model.AddressSearchRequest;
import org.egov.ptr.user.model.AddressV2;
import org.egov.ptr.user.model.CitizenSearchResponse;
import org.egov.ptr.user.model.CitizenUser;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Resolves a citizen and a personal address in egov-user before a pet application is stored.
 * A mobile-number match is reused only when the normalized name and the state tenant also match.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

	private final ServiceRequestRepository serviceRequestRepository;
	private final ObjectMapper objectMapper;
	private final PetConfiguration config;

	/**
	 * @param serviceRequestRepository HTTP client for egov-user calls
	 * @param objectMapper             mapper for egov-user responses
	 * @param config                   hosts and paths for egov-user
	 */
	public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository, ObjectMapper objectMapper,
			PetConfiguration config) {
		this.serviceRequestRepository = serviceRequestRepository;
		this.objectMapper = objectMapper;
		this.config = config;
	}

	/**
	 * Searches egov-user by mobile number and state tenant. Reuses the user only when the normalized name
	 * matches. A name or tenant mismatch is a business error and does not create a second user. A
	 * client-supplied {@code existingUserUuid} is accepted only when it is the uuid that was just resolved.
	 *
	 * @param requestInfo      caller context
	 * @param existingUserUuid uuid sent by the client, if any
	 * @param userInput        name, mobile and email from the application
	 * @param addressInput     optional address included on user create
	 * @param tenantId         application tenant (city or state)
	 * @param autoCreateFlag   when true, creates the citizen if the mobile is new
	 * @return resolved egov-user uuid
	 */
	public String resolveOrCreateUserUuid(RequestInfo requestInfo, String existingUserUuid, User userInput,
			AddressV2 addressInput, String tenantId, boolean autoCreateFlag) {
		if (userInput == null || StringUtils.isBlank(userInput.getMobileNumber()) || StringUtils.isBlank(tenantId)) {
			throw new CustomException(PTRConstants.USER_UUID_REQUIRED, PTRConstants.USER_UUID_REQUIRED_MESSAGE);
		}

		String stateTenantId = toStateTenant(tenantId);
		List<CitizenUser> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, null);
		String resolvedUuid;
		if (!CollectionUtils.isEmpty(matched)) {
			CitizenUser existing = pickMatchingUser(matched, userInput.getName(), stateTenantId);
			if (StringUtils.isBlank(existing.getUuid())) {
				throw new CustomException(PTRConstants.USER_CREATE_FAILED, PTRConstants.USER_CREATE_FAILED_MESSAGE);
			}
			resolvedUuid = existing.getUuid();
		} else if (!autoCreateFlag) {
			throw new CustomException(PTRConstants.USER_UUID_REQUIRED, PTRConstants.USER_UUID_REQUIRED_MESSAGE);
		} else {
			resolvedUuid = createUser(requestInfo, userInput, addressInput, tenantId, stateTenantId);
		}

		if (StringUtils.isNotBlank(existingUserUuid) && !existingUserUuid.trim().equals(resolvedUuid)) {
			throw new CustomException(PTRConstants.INVALID_USER_UUID, PTRConstants.INVALID_USER_UUID_MESSAGE);
		}
		return resolvedUuid;
	}

	/**
	 * Reuses {@code existingAddressId} after checking it belongs to {@code userUuid}, or creates the address in
	 * egov-user.
	 *
	 * @param requestInfo       caller context
	 * @param existingAddressId address id sent by the client, if any
	 * @param userUuid          citizen the address must belong to
	 * @param addressInput      personal address from the application
	 * @param tenantId          application tenant
	 * @param autoCreateFlag    when true, creates the address if no id was supplied
	 * @return egov-user address id
	 */
	public Long resolveOrCreateAddressId(RequestInfo requestInfo, Long existingAddressId, String userUuid,
			AddressV2 addressInput, String tenantId, boolean autoCreateFlag) {
		if (existingAddressId != null) {
			verifyAddressOwnership(requestInfo, userUuid, tenantId, existingAddressId);
			return existingAddressId;
		}
		if (!autoCreateFlag || addressInput == null || StringUtils.isBlank(userUuid)) {
			throw new CustomException(PTRConstants.ADDRESS_ID_REQUIRED, PTRConstants.ADDRESS_ID_REQUIRED_MESSAGE);
		}

		if (StringUtils.isBlank(addressInput.getTenantId())) {
			addressInput.setTenantId(tenantId);
		}
		if (StringUtils.isBlank(addressInput.getUuid())) {
			addressInput.setUuid(userUuid);
		}

		StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserAddressCreateEndpoint());
		AddressRequest request = AddressRequest.builder().requestInfo(requestInfo).uuid(userUuid)
				.address(addressInput).build();

		Optional<Object> raw;
		try {
			raw = serviceRequestRepository.fetchResult(uri, request);
		} catch (ServiceCallException ex) {
			if (ex.getError() != null && ex.getError().contains(PTRConstants.DUPLICATE_ADDRESS)) {
				Long existingId = findExistingAddressId(requestInfo, userUuid, addressInput.getTenantId(),
						addressInput);
				if (existingId != null) {
					return existingId;
				}
			}
			throw ex;
		}
		AddressResponse response = raw.map(r -> objectMapper.convertValue(r, AddressResponse.class)).orElse(null);
		if (response == null || CollectionUtils.isEmpty(response.getAddress())
				|| response.getAddress().get(0).getId() == null) {
			throw new CustomException(PTRConstants.ADDRESS_CREATE_FAILED, PTRConstants.ADDRESS_CREATE_FAILED_MESSAGE);
		}
		return response.getAddress().get(0).getId();
	}

	/**
	 * Resolves a mobile number to citizen uuids for application search. One egov-user call.
	 *
	 * @param requestInfo  caller context
	 * @param tenantId     application tenant; narrowed to the state tenant before search
	 * @param mobileNumber plaintext mobile number
	 * @return distinct uuids, possibly empty
	 */
	public List<String> searchUserUuids(RequestInfo requestInfo, String tenantId, String mobileNumber) {
		if (StringUtils.isBlank(mobileNumber)) {
			return Collections.emptyList();
		}
		List<CitizenUser> users = searchUsers(requestInfo, toStateTenant(tenantId), mobileNumber, null, null);
		return users.stream().map(CitizenUser::getUuid).filter(StringUtils::isNotBlank).distinct()
				.collect(Collectors.toList());
	}

	/**
	 * Loads every requested citizen in a single {@code /user/_search} call.
	 *
	 * @param requestInfo caller context
	 * @param uuids       citizen uuids from the current page
	 * @return users keyed by uuid
	 */
	public Map<String, CitizenUser> fetchUsersMap(RequestInfo requestInfo, Collection<String> uuids) {
		if (CollectionUtils.isEmpty(uuids)) {
			return Collections.emptyMap();
		}
		List<String> distinctUuids = uuids.stream().filter(StringUtils::isNotBlank).distinct()
				.collect(Collectors.toList());
		if (distinctUuids.isEmpty()) {
			return Collections.emptyMap();
		}
		return searchUsers(requestInfo, null, null, null, distinctUuids).stream()
				.filter(user -> StringUtils.isNotBlank(user.getUuid()))
				.collect(Collectors.toMap(CitizenUser::getUuid, Function.identity(), (left, right) -> left,
						LinkedHashMap::new));
	}

	/**
	 * Loads active addresses for each distinct citizen and indexes them by address id. One
	 * {@code /address/_search} call per distinct citizen, not per application row.
	 *
	 * @param requestInfo caller context
	 * @param userUuids   distinct citizen uuids on the page
	 * @return addresses keyed by id
	 */
	public Map<Long, AddressV2> fetchAddressesMap(RequestInfo requestInfo, List<String> userUuids) {
		Map<Long, AddressV2> addressesMap = new LinkedHashMap<>();
		if (CollectionUtils.isEmpty(userUuids)) {
			return addressesMap;
		}
		for (String userUuid : userUuids) {
			if (StringUtils.isBlank(userUuid)) {
				continue;
			}
			AddressSearchRequest request = AddressSearchRequest.builder().requestInfo(requestInfo).uuid(userUuid)
					.build();
			for (AddressV2 addr : searchAddresses(request)) {
				if (addr != null && addr.getId() != null) {
					addressesMap.putIfAbsent(addr.getId(), addr);
				}
			}
		}
		return addressesMap;
	}

	private String createUser(RequestInfo requestInfo, User userInput, AddressV2 addressInput, String tenantId,
			String stateTenantId) {
		addUserDefaultFields(userInput, stateTenantId);
		StringBuilder createUri = new StringBuilder(config.getUserHost()).append(config.getUserContextPath())
				.append(config.getUserCreateEndpoint());
		@SuppressWarnings("unchecked")
		Map<String, Object> userMap = objectMapper.convertValue(userInput, Map.class);
		if (addressInput != null) {
			if (StringUtils.isBlank(addressInput.getTenantId())) {
				addressInput.setTenantId(tenantId);
			}
			userMap.put("addresses", List.of(addressInput));
		}
		Map<String, Object> requestMap = new LinkedHashMap<>();
		requestMap.put("RequestInfo", requestInfo);
		requestMap.put("user", userMap);

		CitizenSearchResponse response = serviceRequestRepository.fetchResult(createUri, requestMap)
				.map(r -> objectMapper.convertValue(r, CitizenSearchResponse.class)).orElse(null);
		if (response == null || CollectionUtils.isEmpty(response.getUser())
				|| StringUtils.isBlank(response.getUser().get(0).getUuid())) {
			throw new CustomException(PTRConstants.USER_CREATE_FAILED, PTRConstants.USER_CREATE_FAILED_MESSAGE);
		}
		return response.getUser().get(0).getUuid();
	}

	private void addUserDefaultFields(User userInput, String stateTenantId) {
		Role role = Role.builder().code(PTRConstants.CITIZEN).name(PTRConstants.CITIZEN_ROLE_NAME)
				.tenantId(stateTenantId).build();
		userInput.setRoles(Collections.singletonList(role));
		userInput.setType(PTRConstants.CITIZEN);
		userInput.setUserName(userInput.getMobileNumber());
		userInput.setTenantId(stateTenantId);
	}

	private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, String tenantId, Long addressId) {
		if (StringUtils.isBlank(userUuid)) {
			throw new CustomException(PTRConstants.INVALID_ADDRESS_ID, PTRConstants.INVALID_ADDRESS_ID_MESSAGE);
		}
		AddressSearchRequest searchRequest = AddressSearchRequest.builder().requestInfo(requestInfo).uuid(userUuid)
				.tenantId(tenantId).build();
		boolean owned = searchAddresses(searchRequest).stream().anyMatch(addr -> addressId.equals(addr.getId()));
		if (!owned) {
			throw new CustomException(PTRConstants.INVALID_ADDRESS_ID, PTRConstants.INVALID_ADDRESS_ID_MESSAGE);
		}
	}

	private Long findExistingAddressId(RequestInfo requestInfo, String userUuid, String tenantId,
			AddressV2 addressInput) {
		AddressSearchRequest searchRequest = AddressSearchRequest.builder().requestInfo(requestInfo).uuid(userUuid)
				.tenantId(tenantId).build();
		for (AddressV2 existing : searchAddresses(searchRequest)) {
			if (existing.getId() != null
					&& StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getAddress()),
							StringUtils.trimToEmpty(addressInput.getAddress()))
					&& StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getCity()),
							StringUtils.trimToEmpty(addressInput.getCity()))
					&& StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getPinCode()),
							StringUtils.trimToEmpty(addressInput.getPinCode()))) {
				return existing.getId();
			}
		}
		return null;
	}

	private List<AddressV2> searchAddresses(AddressSearchRequest request) {
		StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserAddressSearchEndpoint());
		AddressResponse response = serviceRequestRepository.fetchResult(uri, request)
				.map(r -> objectMapper.convertValue(r, AddressResponse.class)).orElse(null);
		if (response == null || CollectionUtils.isEmpty(response.getAddress())) {
			return Collections.emptyList();
		}
		return response.getAddress();
	}

	private List<CitizenUser> searchUsers(RequestInfo requestInfo, String tenantId, String mobileNumber, String name,
			List<String> uuids) {
		Map<String, Object> searchRequest = new LinkedHashMap<>();
		searchRequest.put("RequestInfo", requestInfo);
		searchRequest.put("tenantId", tenantId);
		searchRequest.put("mobileNumber", StringUtils.trimToNull(mobileNumber));
		searchRequest.put("name", StringUtils.trimToNull(name));
		searchRequest.put("userType", PTRConstants.CITIZEN);
		if (!CollectionUtils.isEmpty(uuids)) {
			searchRequest.put("uuid", new ArrayList<>(uuids));
		}
		StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserSearchEndpoint());
		CitizenSearchResponse response = serviceRequestRepository.fetchResult(uri, searchRequest)
				.map(r -> objectMapper.convertValue(r, CitizenSearchResponse.class)).orElse(null);
		return response != null && response.getUser() != null ? response.getUser() : Collections.emptyList();
	}

	/**
	 * Mobile number alone is not enough. The normalized name and the state tenant must match. A mismatch is not
	 * merged and is not turned into a second user.
	 */
	private CitizenUser pickMatchingUser(List<CitizenUser> candidates, String requestedName, String stateTenantId) {
		if (StringUtils.isBlank(requestedName)) {
			log.warn("Citizen mobile matched an existing user but the request has no name; refusing to reuse");
			throw new CustomException(PTRConstants.USER_IDENTITY_CONFLICT, PTRConstants.USER_IDENTITY_CONFLICT_MESSAGE);
		}
		String normalizedTarget = normalizeName(requestedName);
		for (CitizenUser candidate : candidates) {
			if (!Objects.equals(normalizedTarget, normalizeName(candidate.getName()))) {
				continue;
			}
			if (!tenantMatches(candidate.getTenantId(), stateTenantId)) {
				log.warn("Citizen name matched but tenant did not; refusing to reuse userUuid={}",
						candidate.getUuid());
				throw new CustomException(PTRConstants.USER_TENANT_MISMATCH, PTRConstants.USER_TENANT_MISMATCH_MESSAGE);
			}
			return candidate;
		}
		log.warn("Citizen mobile matched an existing user whose name did not; refusing to reuse or create");
		throw new CustomException(PTRConstants.USER_IDENTITY_CONFLICT, PTRConstants.USER_IDENTITY_CONFLICT_MESSAGE);
	}

	private boolean tenantMatches(String userTenantId, String stateTenantId) {
		if (StringUtils.isBlank(userTenantId)) {
			return true;
		}
		if (StringUtils.isBlank(stateTenantId)) {
			return false;
		}
		return userTenantId.equals(stateTenantId) || userTenantId.startsWith(stateTenantId + ".");
	}

	private String normalizeName(String name) {
		if (name == null) {
			return "";
		}
		return name.trim().toLowerCase().replaceAll("\\s+", " ");
	}

	private String toStateTenant(String tenantId) {
		if (StringUtils.isBlank(tenantId)) {
			return null;
		}
		return tenantId.split("\\.")[0];
	}
}
