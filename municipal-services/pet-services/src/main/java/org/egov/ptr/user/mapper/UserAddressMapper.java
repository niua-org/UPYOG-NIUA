package org.egov.ptr.user.mapper;

import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.User;
import digit.models.coremodels.user.AddressV2;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.models.PetRegistrationApplication;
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
				: addr.getLocality();
		return AddressV2.builder().addressType(PTRConstants.ADDRESS_TYPE_OTHER).addressType(PTRConstants.ADDRESS_TYPE_OTHER)
				.houseNumber(addr.getHouseNumber()).houseName(addr.getHouseName())
				.streetName(addr.getStreetName()).address(addr.getAddress())
				.address2(addr.getAddress2()).landmark(addr.getLandmark()).locality(locality)
				.city(addr.getCity()).pinCode(addr.getPinCode()).tenantId(tenantId)
				.latitude(addr.getLatitude()).longitude(addr.getLongitude())
				.additionalInfo(addr.getAdditionalInfo() != null ? addr.getAdditionalInfo()
						: (addr.getHouseNumber() == null ? null : Map.of("doorNo", addr.getHouseNumber())))
				.build();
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
		if (resolved == null) {
			return address;
		}
		if (resolved.getId() != null) address.setId(resolved.getId());
		if (resolved.getUuid() != null) address.setUuid(resolved.getUuid());
		if (resolved.getTenantId() != null) address.setTenantId(resolved.getTenantId());
		if (resolved.getHouseNumber() != null) address.setHouseNumber(resolved.getHouseNumber());
		if (resolved.getHouseName() != null) address.setHouseName(resolved.getHouseName());
		if (resolved.getStreetName() != null) address.setStreetName(resolved.getStreetName());
		if (resolved.getAddress() != null) address.setAddress(resolved.getAddress());
		if (resolved.getAddress2() != null) address.setAddress2(resolved.getAddress2());
		if (resolved.getLandmark() != null) address.setLandmark(resolved.getLandmark());
		if (resolved.getCity() != null) address.setCity(resolved.getCity());
		if (resolved.getPinCode() != null) address.setPinCode(resolved.getPinCode());
		if (resolved.getLocality() != null) address.setLocality(resolved.getLocality());
		if (resolved.getWard() != null) address.setWard(resolved.getWard());
		if (resolved.getType() != null) address.setType(resolved.getType());
		if (resolved.getAddressType() != null) address.setAddressType(resolved.getAddressType());
		if (resolved.getStatus() != null) address.setStatus(resolved.getStatus());
		if (resolved.getVersion() != null) address.setVersion(resolved.getVersion());
		if (resolved.getFilestoreId() != null) address.setFilestoreId(resolved.getFilestoreId());
		if (resolved.getAdditionalInfo() != null) address.setAdditionalInfo(resolved.getAdditionalInfo());
		if (resolved.getLatitude() != null) address.setLatitude(resolved.getLatitude());
		if (resolved.getLongitude() != null) address.setLongitude(resolved.getLongitude());
		if (StringUtils.isBlank(address.getHouseNumber())
				&& resolved.getAdditionalInfo() instanceof Map<?, ?> additionalMap
				&& additionalMap.get("doorNo") instanceof String doorNo) {
			address.setHouseNumber(doorNo);
		}
		return address;
	}
}
