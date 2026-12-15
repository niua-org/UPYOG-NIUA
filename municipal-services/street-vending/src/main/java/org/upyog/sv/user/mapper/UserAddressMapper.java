package org.upyog.sv.user.mapper;

import java.util.Map;

import java.text.SimpleDateFormat;
import java.util.Date;

import org.egov.common.contract.request.User;
import org.springframework.stereotype.Component;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.user.model.AddressV2;
import org.upyog.sv.web.models.Address;
import org.upyog.sv.web.models.VendorDetail;

/**
 * Single-responsibility mapper converting between {@code egov-user} DTOs
 * and {@code street-vending} vendor/address models.
 */
@Component
public class UserAddressMapper {

    /**
     * Maps a {@link VendorDetail} input into an {@code egov-user} {@link User} payload.
     *
     * @param vendor vendor details from the street-vending request
     * @return {@link User} payload for {@code egov-user}, or {@code null} if {@code vendor} is {@code null}
     */
    public User toUserInput(VendorDetail vendor) {
        if (vendor == null) {
            return null;
        }
        return User.builder()
                .name(vendor.getName())
                .mobileNumber(vendor.getMobileNo())
                .emailId(vendor.getEmailId())
                .build();
    }

    /**
     * Enriches a {@link VendorDetail} from a raw {@code egov-user} {@code /v2/_search} user map,
     * including {@code fatherName}, {@code dob}, {@code gender}, and {@code userCategory}.
     *
     * @param vendor  target {@link VendorDetail} to populate
     * @param userMap raw user attribute map returned by {@code egov-user}
     */
    public void enrichVendorFromUserMap(VendorDetail vendor, Map<String, Object> userMap) {
        if (vendor == null || userMap == null) {
            return;
        }
        if (userMap.get("uuid") != null) {
            vendor.setUserUuid(userMap.get("uuid").toString());
        }
        if (userMap.get("name") != null) {
            vendor.setName(userMap.get("name").toString());
        }
        if (userMap.get("mobileNumber") != null) {
            vendor.setMobileNo(userMap.get("mobileNumber").toString());
        }
        if (userMap.get("emailId") != null) {
            vendor.setEmailId(userMap.get("emailId").toString());
        }
        Object father = userMap.get("fatherOrHusbandName") != null
                ? userMap.get("fatherOrHusbandName")
                : userMap.get("fatherName");
        if (father != null) {
            vendor.setFatherName(father.toString());
        }
        if (userMap.get("dob") != null) {
            vendor.setDob(formatDob(userMap.get("dob")));
        }
        if (userMap.get("gender") != null) {
            String g = userMap.get("gender").toString().trim();
            if (!g.isEmpty()) {
                vendor.setGender(g.charAt(0));
            }
        }
        if (userMap.get("userCategory") != null) {
            vendor.setUserCategory(userMap.get("userCategory").toString());
        }
    }

    /**
     * Formats an {@code egov-user} date-of-birth value (epoch millis or {@code yyyy-MM-dd})
     * into {@code dd-MM-yyyy}.
     *
     * @param dobObj raw {@code dob} value from {@code egov-user}
     * @return formatted date string
     */
    private String formatDob(Object dobObj) {
        if (dobObj instanceof Number) {
            return new SimpleDateFormat(StreetVendingConstants.DATEFORMAT)
                    .format(new Date(((Number) dobObj).longValue()));
        }
        String raw = dobObj.toString().trim();
        if (raw.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            String[] parts = raw.substring(0, 10).split("-");
            return parts[2] + "-" + parts[1] + "-" + parts[0];
        }
        return raw;
    }

    /**
     * Maps a street-vending {@link Address} input into an {@code egov-user} {@link AddressV2} payload.
     *
     * @param addr        address details from the vendor request
     * @param addressType address type ({@code PERMANENT} or {@code CORRESPONDENCE})
     * @param tenantId    tenant identifier for the address
     * @return {@link AddressV2} payload for {@code /address/_create}, or {@code null} if {@code addr} is {@code null}
     */
    public AddressV2 toAddressV2Input(Address addr, String addressType, String tenantId) {
        if (addr == null) {
            return null;
        }
        String resolvedType = addressType != null ? addressType : addr.getAddressType();
        return AddressV2.builder()
                .type(resolvedType)
                .addressType(resolvedType)
                .houseNumber(addr.getHouseNo())
                .streetName(addr.getStreetName())
                .address(addr.getAddressLine1())
                .address2(addr.getAddressLine2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocalityCode() != null ? addr.getLocalityCode() : addr.getLocality())
                .city(addr.getCityCode() != null ? addr.getCityCode() : addr.getCity())
                .pinCode(addr.getPincode())
                .tenantId(tenantId)
                .build();
    }

    /**
     * Maps an {@code egov-user} {@link AddressV2} record into a street-vending {@link Address} response DTO.
     *
     * @param addr     {@link AddressV2} record returned by {@code egov-user}
     * @param vendorId vendor identifier to associate with the address
     * @return mapped {@link Address}, or {@code null} if {@code addr} is {@code null}
     */
    public Address toSvAddress(AddressV2 addr, String vendorId) {
        if (addr == null) {
            return null;
        }
        String resolvedType = addr.getAddressType() != null ? addr.getAddressType() : addr.getType();
        return Address.builder()
                .addressId(addr.getId() != null ? String.valueOf(addr.getId()) : null)
                .vendorId(vendorId)
                .houseNo(addr.getHouseNumber())
                .streetName(addr.getStreetName())
                .addressLine1(addr.getAddress())
                .addressLine2(addr.getAddress2())
                .landmark(addr.getLandmark())
                .locality(addr.getLocality())
                .localityCode(addr.getLocality())
                .city(addr.getCity())
                .cityCode(addr.getCity())
                .pincode(addr.getPinCode())
                .addressType(resolvedType)
                .build();
    }
}
