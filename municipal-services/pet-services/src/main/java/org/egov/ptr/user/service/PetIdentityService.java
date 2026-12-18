package org.egov.ptr.user.service;

import java.util.List;
import java.util.LinkedHashMap;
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
 * Applicant DOB is never persisted or restored; other copied identity fields
 * are stripped from the persisted object and restored on the API response where required.
 */
@Service
@Slf4j
public class PetIdentityService {

	private final UserIdentityResolutionService resolutionService;
	private final UserAddressMapper userAddressMapper;
	private final PetConfiguration configuration;
	private final PetAdditionalInfoEncryptionService additionalInfoEncryptionService;

	/**
	 * @param resolutionService egov-user identity and address resolution
	 * @param userAddressMapper address and applicant mapping
	 * @param configuration     address auto-create setting
	 * @param additionalInfoEncryptionService validates and encrypts application-only contact details
	 */
	public PetIdentityService(UserIdentityResolutionService resolutionService, UserAddressMapper userAddressMapper,
			PetConfiguration configuration, PetAdditionalInfoEncryptionService additionalInfoEncryptionService) {
		this.resolutionService = resolutionService;
		this.userAddressMapper = userAddressMapper;
		this.configuration = configuration;
		this.additionalInfoEncryptionService = additionalInfoEncryptionService;
	}

	/**
	 * Resolves {@code userUuid} and {@code addressId}, then clears copied identity so the persister does not
	 * write a second copy. Door number and coordinates stay in the module address; mapped personal address
	 * fields are stored in egov-user. Father name stays on the application.
	 *
	 * @param requestInfo caller context
	 * @param application application after validation
	 * @return snapshot used to put approved personal details back on the API response
	 */
	public IdentitySnapshot resolveAndStrip(RequestInfo requestInfo, PetRegistrationApplication application) {
		Address address = application.getAddress();
		Map<String, Object> additionalInfo = additionalInfoEncryptionService.sanitize(application.getAdditionalInfo());
		boolean emailWithheldFromUser = additionalInfo != null && additionalInfo.containsKey("emailId");
		if (!emailWithheldFromUser && StringUtils.isNotBlank(application.getEmailId())) {
			additionalInfo = additionalInfoEncryptionService.sanitize(Map.of("emailId", application.getEmailId()));
		}
		Map<String, Object> encryptedAdditionalInfo = additionalInfoEncryptionService.encrypt(additionalInfo,
				application.getId());
		String alternateMobileNo = additionalInfoEncryptionService
				.sanitizeAlternateMobileNo(application.getAlternateMobileNo());
		String encryptedAlternateMobileNo = additionalInfoEncryptionService.encryptAlternateMobileNo(
				alternateMobileNo, application.getId());
		User userInput = userAddressMapper.toUserInput(application);
		if (emailWithheldFromUser) {
			userInput.setEmailId(null);
		}
		AddressV2 addressInput = userAddressMapper.toAddressV2Input(address, application.getTenantId());

		String userUuid = resolutionService.resolveUserUuid(requestInfo, application.getUserUuid(), userInput, application.getTenantId());

		Long addressId = resolveAddress(requestInfo, application, userUuid, addressInput);
		if (addressInput != null && addressId == null) {
			throw new CustomException(PTRConstants.ADDRESS_CREATE_FAILED,
					PTRConstants.ADDRESS_CREATE_FAILED_MESSAGE);
		}
		application.setUserUuid(userUuid);
		application.setAddressId(addressId);

		IdentitySnapshot snapshot = IdentitySnapshot.from(application, copyOf(address), additionalInfo,
				alternateMobileNo);
		application.setApplicantName(null);
		application.setEmailId(null);
		application.setDob(null);
		application.setMobileNumber(null);
		application.setAdditionalInfo(encryptedAdditionalInfo);
		application.setAlternateMobileNo(encryptedAlternateMobileNo);
		if (addressId != null && address != null) {
			application.setAddress(Address.builder().id(address.getId()).tenantId(address.getTenantId())
					.registrationId(address.getRegistrationId()).doorNo(address.getDoorNo())
					.latitude(address.getLatitude()).longitude(address.getLongitude()).build());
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
		application.setEmailId(snapshot.additionalInfo() != null
				? (String) snapshot.additionalInfo().get("emailId") : snapshot.email());
		application.setMobileNumber(snapshot.mobile());
		application.setAlternateMobileNo(snapshot.alternateMobileNo());
		application.setAdditionalInfo(null);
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
	 * Decrypts application-only contact fields for authorized detail responses.
	 *
	 * @param applications detail results already scoped to the caller
	 * @param requestInfo caller context for the encryption service
	 */
	public void decryptAdditionalInfo(List<PetRegistrationApplication> applications, RequestInfo requestInfo) {
		if (CollectionUtils.isEmpty(applications)) {
			return;
		}
		for (PetRegistrationApplication application : applications) {
			Map<String, Object> contactInfo = additionalInfoEncryptionService.decrypt(application.getAdditionalInfo(),
					application.getId(), requestInfo);
			if (contactInfo != null && contactInfo.get("emailId") instanceof String emailId) {
				application.setEmailId(emailId);
			}
			application.setAdditionalInfo(null);
			application.setAlternateMobileNo(additionalInfoEncryptionService.decryptAlternateMobileNo(
					application.getAlternateMobileNo(), application.getId(), requestInfo));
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

	/** Resolves the address reference or reports an address-specific failure. */
	private Long resolveAddress(RequestInfo requestInfo, PetRegistrationApplication application, String userUuid,
			AddressV2 addressInput) {
		if (addressInput == null && application.getAddressId() == null) {
			return null;
		}
		try {
			return resolutionService.resolveOrCreateAddressId(requestInfo, application.getAddressId(), userUuid,
					addressInput, application.getTenantId(), configuration.isAddressAutoCreate());
		} catch (CustomException ex) {
			if (PTRConstants.INVALID_ADDRESS_ID.equals(ex.getCode())
					|| PTRConstants.ADDRESS_ID_REQUIRED.equals(ex.getCode())) {
				throw ex;
			}
			throw new CustomException(PTRConstants.ADDRESS_CREATE_FAILED,
					PTRConstants.ADDRESS_CREATE_FAILED_MESSAGE);
		} catch (RuntimeException ex) {
			throw new CustomException(PTRConstants.ADDRESS_CREATE_FAILED,
					PTRConstants.ADDRESS_CREATE_FAILED_MESSAGE);
		}
	}

	/** Overlays resolved citizen details, retaining legacy fields when the user is unavailable. */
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

	/** Overlays the referenced user address while retaining module-owned address fields. */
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

	/** Copies the submitted address before the persister payload is stripped. */
	private Address copyOf(Address source) {
		if (source == null) {
			return null;
		}
		return Address.builder().id(source.getId()).tenantId(source.getTenantId())
				.registrationId(source.getRegistrationId()).doorNo(source.getDoorNo()).houseNo(source.getHouseNo())
				.latitude(source.getLatitude())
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
	 * @param address        personal address submitted on the request
	 * @param userUuid       resolved egov-user uuid
	 * @param addressId      resolved egov-user address id
	 * @param additionalInfo plaintext application-only email
	 * @param alternateMobileNo plaintext application-only alternate mobile
	 */
	public record IdentitySnapshot(String name, String email, String mobile, Address address, String userUuid,
			Long addressId, Map<String, Object> additionalInfo, String alternateMobileNo) {

		/**
		 * Captures the fields that must not be persisted as copies.
		 *
		 * @param application application on the request, already carrying the resolved references
		 * @param address        copy of the personal address submitted on the request
		 * @param additionalInfo plaintext application-only email
		 * @param alternateMobileNo plaintext application-only alternate mobile
		 * @return snapshot of those values
		 */
		public static IdentitySnapshot from(PetRegistrationApplication application, Address address,
				Map<String, Object> additionalInfo, String alternateMobileNo) {
			return new IdentitySnapshot(application.getApplicantName(), application.getEmailId(),
					application.getMobileNumber(), address, application.getUserUuid(), application.getAddressId(),
					additionalInfo == null ? null : new LinkedHashMap<>(additionalInfo), alternateMobileNo);
		}
	}
}
