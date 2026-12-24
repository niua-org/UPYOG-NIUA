package org.egov.ptr.user.mapper;

import org.egov.common.contract.request.User;
import org.egov.ptr.models.Address;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.user.model.AddressV2;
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
	public AddressV2 toAddressV2Input(Address addr, String tenantId) {
		if (addr == null) {
			return null;
		}
		String locality = addr.getLocality() == null ? null
				: addr.getLocality().getCode() != null ? addr.getLocality().getCode() : addr.getLocality().getName();
		return AddressV2.builder().type(PTRConstants.ADDRESS_TYPE_OTHER).addressType(PTRConstants.ADDRESS_TYPE_OTHER)
				.houseNumber(addr.getHouseNo()).houseName(addr.getBuildingName())
				.streetName(addr.getStreet()).address(addr.getAddressLine1())
				.address2(addr.getAddressLine2()).landmark(addr.getLandmark()).locality(locality)
				.city(addr.getCity()).pinCode(addr.getPincode()).tenantId(tenantId)
				.latitude(addr.getLatitude()).longitude(addr.getLongitude())
				.additionalInfo(addr.getDoorNo() == null ? null : Map.of("doorNo", addr.getDoorNo())).build();
	}

	/**
	 * Copies the egov-user owned fields of {@code resolved} onto {@code target}. Module-owned fields such as
	 * row ids on {@code target} are left untouched; coordinates and door number come from egov-user.
	 *
	 * @param resolved address returned by egov-user
	 * @param target   address of the application, created when null
	 * @return the address to set on the application
	 */
	public Address overlay(AddressV2 resolved, Address target) {
		Address address = target != null ? target : new Address();
		address.setHouseNo(resolved.getHouseNumber());
		address.setBuildingName(resolved.getHouseName());
		address.setStreet(resolved.getStreetName());
		address.setAddressLine1(resolved.getAddress());
		address.setAddressLine2(resolved.getAddress2());
		address.setLandmark(resolved.getLandmark());
		address.setCity(resolved.getCity());
		address.setPincode(resolved.getPinCode());
		if (resolved.getLatitude() != null) {
			address.setLatitude(resolved.getLatitude());
		}
		if (resolved.getLongitude() != null) {
			address.setLongitude(resolved.getLongitude());
		}
		if (resolved.getAdditionalInfo() != null && resolved.getAdditionalInfo().get("doorNo") instanceof String doorNo) {
			address.setDoorNo(doorNo);
		}
		address.setLocality(resolved.getLocality() == null ? null
				: Boundary.builder().code(resolved.getLocality()).name(resolved.getLocality()).build());
		return address;
	}
}
