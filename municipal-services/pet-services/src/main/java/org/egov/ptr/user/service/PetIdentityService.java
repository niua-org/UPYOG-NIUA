package org.egov.ptr.user.service;

import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.Address;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetDetails;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.egov.ptr.user.model.AddressV2;
import org.egov.ptr.user.model.CitizenUser;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * Attaches egov-user references on write and fills personal details on read.
 * Copied identity is removed from the object that is persisted and restored only on the API response.
 */
@Service
@Slf4j
public class PetIdentityService {

	private final UserIdentityResolutionService resolutionService;
	private final UserAddressMapper userAddressMapper;
	private final PetConfiguration configuration;

	/**
	 * @param resolutionService egov-user search and create
	 * @param userAddressMapper address and applicant mapping
	 * @param configuration     auto-create flags
	 */
	public PetIdentityService(UserIdentityResolutionService resolutionService, UserAddressMapper userAddressMapper,
			PetConfiguration configuration) {
		this.resolutionService = resolutionService;
		this.userAddressMapper = userAddressMapper;
		this.configuration = configuration;
	}

	/**
	 * Resolves {@code userUuid} and {@code addressId}, then clears copied identity so the persister does not
	 * write a second copy. Door number, coordinates and the father name stay on the application. The personal
	 * address columns are cleared only when egov-user holds the address; otherwise the legacy address is kept so
	 * no data is lost.
	 *
	 * @param requestInfo caller context
	 * @param application application after validation
	 * @return snapshot used to put personal details back on the API response
	 */
	public IdentitySnapshot resolveAndStrip(RequestInfo requestInfo, PetRegistrationApplication application) {
		Address address = application.getAddress();
		User userInput = userAddressMapper.toUserInput(application);
		AddressV2 addressInput = userAddressMapper.toAddressV2Input(address, application.getTenantId());

		String userUuid = resolutionService.resolveOrCreateUserUuid(requestInfo, application.getUserUuid(), userInput,
				addressInput, application.getTenantId(), configuration.isUserAutoCreate());

		Long addressId = resolveAddress(requestInfo, application, userUuid, addressInput);
		application.setUserUuid(userUuid);
		application.setAddressId(addressId);

		IdentitySnapshot snapshot = IdentitySnapshot.from(application, copyOf(address));
		application.setApplicantName(null);
		application.setEmailId(null);
		application.setMobileNumber(null);
		if (addressId != null && address != null) {
			clearPersonalAddress(address);
		}
		return snapshot;
	}

	/**
	 * Puts the personal details from {@code snapshot} back on the application returned to the caller. Those
	 * values are not written again by the persister.
	 *
	 * @param application application that was persisted
	 * @param snapshot    details captured before they were cleared
	 */
	public void restoreResponse(PetRegistrationApplication application, IdentitySnapshot snapshot) {
		if (application == null || snapshot == null) {
			return;
		}
		application.setUserUuid(snapshot.userUuid());
		application.setAddressId(snapshot.addressId());
		application.setApplicantName(snapshot.name());
		application.setEmailId(snapshot.email());
		application.setMobileNumber(snapshot.mobile());
		application.setAddress(snapshot.address());
	}

	/**
	 * Adds citizen uuids for a plaintext mobile search. Failure leaves the legacy mobile filter in place.
	 *
	 * @param criteria    search criteria still holding the plaintext mobile
	 * @param requestInfo caller context
	 */
	public void applyMobileUserFilter(PetApplicationSearchCriteria criteria, RequestInfo requestInfo) {
		if (criteria == null) {
			return;
		}
		criteria.setUserUuids(null);
		if (StringUtils.isBlank(criteria.getMobileNumber())) {
			return;
		}
		try {
			criteria.setUserUuids(resolutionService.searchUserUuids(requestInfo, criteria.getTenantId(),
					criteria.getMobileNumber().trim()));
		} catch (RuntimeException ex) {
			log.warn("egov-user mobile lookup failed; pet search will use the legacy mobile column only");
		}
	}

	/**
	 * Fills name, mobile, email and personal address from one user batch and one address lookup per distinct
	 * citizen. Rows egov-user cannot resolve keep their legacy columns. A failure never fails the search.
	 *
	 * @param applications page of applications already loaded from the module tables
	 * @param requestInfo  caller context
	 * @param summaryOnly  when true, skip the personal address lookup
	 */
	public void enrich(List<PetRegistrationApplication> applications, RequestInfo requestInfo, boolean summaryOnly) {
		if (CollectionUtils.isEmpty(applications)) {
			return;
		}
		try {
			List<String> userUuids = applications.stream().map(PetRegistrationApplication::getUserUuid)
					.filter(StringUtils::isNotBlank).distinct().toList();
			Map<String, CitizenUser> users = resolutionService.fetchUsersMap(requestInfo, userUuids);
			Map<Long, AddressV2> addresses = summaryOnly ? Map.of()
					: resolutionService.fetchAddressesMap(requestInfo, userUuids);
			for (PetRegistrationApplication application : applications) {
				applyUser(application, users.get(application.getUserUuid()));
				if (!summaryOnly) {
					applyAddress(application, addresses);
				}
			}
		} catch (RuntimeException ex) {
			log.warn("egov-user enrichment failed; pet applications will use legacy applicant columns");
		}
	}

	/**
	 * Reduces an application to the fields a list page needs: ids, number, status, dates, applicant name and the
	 * pet's name, type and breed. Contact details, address, documents and clinic data are removed.
	 *
	 * @param application application loaded from the module tables and enriched
	 * @return a new summary object
	 */
	public PetRegistrationApplication toSummary(PetRegistrationApplication application) {
		PetDetails pet = application.getPetDetails();
		PetDetails petSummary = pet == null ? null
				: PetDetails.builder().id(pet.getId()).petName(pet.getPetName()).petType(pet.getPetType())
						.breedType(pet.getBreedType()).build();
		return PetRegistrationApplication.builder().id(application.getId()).tenantId(application.getTenantId())
				.applicationNumber(application.getApplicationNumber()).userUuid(application.getUserUuid())
				.applicationType(application.getApplicationType()).status(application.getStatus())
				.validityDate(application.getValidityDate()).expireFlag(application.getExpireFlag())
				.applicantName(application.getApplicantName()).auditDetails(application.getAuditDetails())
				.petDetails(petSummary).build();
	}

	/**
	 * Returns whether a citizen caller may view the application, including legacy rows without {@code userUuid}.
	 */
	public boolean isVisibleToCitizen(org.egov.common.contract.request.User caller, PetRegistrationApplication application) {
		if (caller == null || application == null || StringUtils.isBlank(caller.getUuid())) {
			return false;
		}
		String callerUuid = caller.getUuid();
		if (StringUtils.isNotBlank(application.getUserUuid()) && callerUuid.equals(application.getUserUuid())) {
			return true;
		}
		if (application.getAuditDetails() != null
				&& callerUuid.equals(application.getAuditDetails().getCreatedBy())) {
			return true;
		}
		return StringUtils.isBlank(application.getUserUuid())
				&& StringUtils.isNotBlank(application.getMobileNumber())
				&& application.getMobileNumber().equals(caller.getMobileNumber());
	}

	private Long resolveAddress(RequestInfo requestInfo, PetRegistrationApplication application, String userUuid,
			AddressV2 addressInput) {
		if (addressInput == null && application.getAddressId() == null) {
			return null;
		}
		try {
			return resolutionService.resolveOrCreateAddressId(requestInfo, application.getAddressId(), userUuid,
					addressInput, application.getTenantId(), configuration.isAddressAutoCreate());
		} catch (CustomException ex) {
			if (PTRConstants.INVALID_ADDRESS_ID.equals(ex.getCode())) {
				throw ex;
			}
			log.warn("egov-user address resolution failed; application will be stored without addressId");
			return null;
		} catch (RuntimeException ex) {
			log.warn("egov-user address resolution failed; application will be stored without addressId");
			return null;
		}
	}

	private void applyUser(PetRegistrationApplication application, CitizenUser user) {
		if (StringUtils.isBlank(application.getUserUuid())) {
			return;
		}
		if (user == null) {
			log.warn("egov-user returned no citizen for applicationNumber={}; using legacy applicant columns",
					application.getApplicationNumber());
			return;
		}
		application.setApplicantName(user.getName());
		application.setMobileNumber(user.getMobileNumber());
		application.setEmailId(user.getEmailId());
	}

	private void applyAddress(PetRegistrationApplication application, Map<Long, AddressV2> addresses) {
		if (application.getAddressId() == null) {
			return;
		}
		AddressV2 resolved = addresses.get(application.getAddressId());
		if (resolved == null) {
			log.warn("egov-user returned no address for applicationNumber={}; using legacy address columns",
					application.getApplicationNumber());
			return;
		}
		application.setAddress(userAddressMapper.overlay(resolved, application.getAddress()));
	}

	/** Clears the columns egov-user owns; door number, coordinates, type and row ids stay on the module row. */
	private void clearPersonalAddress(Address address) {
		address.setBuildingName(null);
		address.setStreet(null);
		address.setAddressLine1(null);
		address.setAddressLine2(null);
		address.setLandmark(null);
		address.setCity(null);
		address.setPincode(null);
		address.setLocality(null);
		address.setAddressId(null);
	}

	private Address copyOf(Address source) {
		if (source == null) {
			return null;
		}
		return Address.builder().id(source.getId()).tenantId(source.getTenantId())
				.registrationId(source.getRegistrationId()).doorNo(source.getDoorNo()).latitude(source.getLatitude())
				.longitude(source.getLongitude()).addressId(source.getAddressId())
				.addressNumber(source.getAddressNumber()).type(source.getType()).addressLine1(source.getAddressLine1())
				.addressLine2(source.getAddressLine2()).landmark(source.getLandmark()).city(source.getCity())
				.pincode(source.getPincode()).detail(source.getDetail()).buildingName(source.getBuildingName())
				.street(source.getStreet()).locality(source.getLocality()).build();
	}

	/**
	 * Personal details held only so the create response can still return them after the persister payload is
	 * cleared.
	 *
	 * @param name      applicant name
	 * @param email     applicant email
	 * @param mobile    applicant mobile
	 * @param address   personal address submitted on the request
	 * @param userUuid  resolved egov-user uuid
	 * @param addressId resolved egov-user address id
	 */
	public record IdentitySnapshot(String name, String email, String mobile, Address address, String userUuid,
			Long addressId) {

		/**
		 * Captures the fields that must not be persisted as copies.
		 *
		 * @param application application on the request, already carrying the resolved references
		 * @param address     copy of the personal address submitted on the request
		 * @return snapshot of those values
		 */
		public static IdentitySnapshot from(PetRegistrationApplication application, Address address) {
			return new IdentitySnapshot(application.getApplicantName(), application.getEmailId(),
					application.getMobileNumber(), address, application.getUserUuid(), application.getAddressId());
		}
	}
}
