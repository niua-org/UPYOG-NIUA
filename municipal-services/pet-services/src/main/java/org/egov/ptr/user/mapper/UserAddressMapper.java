package org.egov.ptr.user.mapper;

import org.egov.common.contract.request.User;
import digit.models.coremodels.user.AddressV2;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.models.PetRegistrationApplication;
import digit.models.coremodels.user.AddressV2;
import org.egov.ptr.util.PTRConstants;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Maps pet applicant and address models to egov-user payloads and back.
 */
@Component
public class UserAddressMapper {

	/**
	 * Builds an egov-user create/search payload from the applicant on the application.
	 *
	 * @param application pet application submitted by the citizen
	 * @return user payload, or {@code null} when {@code application} is null
	 */
	public User toUserInput(PetRegistrationApplication application) {
		if (application == null) {
			return null;
		}
		return User.builder().name(application.getApplicantName()).mobileNumber(application.getMobileNumber())
				.emailId(application.getEmailId()).build();
	}

	/**
	 * Builds an egov-user address payload, storing the PET door number in address metadata.
	 *
	 * @param addr     personal address submitted with the application
	 * @param tenantId application tenant
	 * @return address payload, or {@code null} when {@code addr} is null
	 */
	public AddressV2 toAddressV2Input(AddressV2 addr, String tenantId) {
		if (addr == null) {
			return null;
		}
		String locality = addr.getLocality() == null ? null
				: addr.getLocality() != null ? addr.getLocality() : addr.getLocality();
		return AddressV2.builder().addressType(PTRConstants.ADDRESS_TYPE_OTHER).addressType(PTRConstants.ADDRESS_TYPE_OTHER)
				.houseNumber(addr.getHouseNumber()).houseName(addr.getHouseName())
				.streetName(addr.getStreetName()).address(addr.getAddress())
				.address2(addr.getAddress2()).landmark(addr.getLandmark()).locality(locality)
				.city(addr.getCity()).pinCode(addr.getPinCode()).tenantId(tenantId)
				.latitude(addr.getLatitude()).longitude(addr.getLongitude())
				.additionalInfo(addr.getHouseNumber() == null ? null : Map.of("doorNo", addr.getHouseNumber())).build();
	}

	/**
	 * Copies the egov-user owned fields of {@code resolved} onto {@code target}. Module-owned fields such as
	 * row ids on {@code target} are left untouched; coordinates and door number come from egov-user.
	 *
	 * @param resolved address returned by egov-user
	 * @param target   address of the application, created when null
	 * @return the address to set on the application
	 */
	public AddressV2 overlay(AddressV2 resolved, AddressV2 target) {
		AddressV2 address = target != null ? target : new AddressV2();
		address.setHouseNumber(resolved.getHouseNumber());
		address.setHouseName(resolved.getHouseName());
		address.setStreetName(resolved.getStreetName());
		address.setAddress(resolved.getAddress());
		address.setAddress2(resolved.getAddress2());
		address.setLandmark(resolved.getLandmark());
		address.setCity(resolved.getCity());
		address.setPinCode(resolved.getPinCode());
		if (resolved.getLatitude() != null) {
			address.setLatitude(resolved.getLatitude());
		}
		if (resolved.getLongitude() != null) {
			address.setLongitude(resolved.getLongitude());
		}
		if (resolved.getAdditionalInfo() != null && ((java.util.Map<?, ?>) resolved.getAdditionalInfo()).get("doorNo") instanceof String doorNo) {
			address.setHouseNumber(doorNo);
		}
		address.setLocality(resolved.getLocality());
		return address;
	}
}
