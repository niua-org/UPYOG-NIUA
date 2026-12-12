package org.upyog.chb.user.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.user.mapper.UserAddressMapper;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.web.models.Address;
import org.upyog.chb.web.models.ApplicantDetail;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;
import org.upyog.chb.web.models.VenueBookingSearchCriteria;

import java.util.List;
import java.util.Map;

/**
 * Attaches egov-user references on write and fills personal details on read.
 * Copied identity is removed from the object that is persisted and restored only on the API response.
 */
@Service
@Slf4j
public class BookingIdentityService {

    private final UserIdentityResolutionService resolutionService;
    private final UserAddressMapper userAddressMapper;
    private final CommunityHallBookingConfiguration configuration;

    /**
     * @param resolutionService egov-user search and create
     * @param userAddressMapper address and applicant mapping
     * @param configuration     auto-create flags
     */
    public BookingIdentityService(UserIdentityResolutionService resolutionService,
                                  UserAddressMapper userAddressMapper,
                                  CommunityHallBookingConfiguration configuration) {
        this.resolutionService = resolutionService;
        this.userAddressMapper = userAddressMapper;
        this.configuration = configuration;
    }

    /**
     * Resolves {@code userUuid} and {@code addressId}, then clears copied identity so the persister
     * does not write a second copy. Bank details and the alternate mobile stay on the applicant.
     *
     * @param request create booking request after enrichment
     * @return snapshot used to put personal details back on the API response
     */
    public IdentitySnapshot resolveAndStrip(VenueBookingRequest request) {
        VenueBookingDetail booking = request.getVenueBookingApplication();
        ApplicantDetail applicant = booking.getApplicantDetail();
        Address address = booking.getAddress();
        User userInput = userAddressMapper.toUserInput(applicant);
        AddressV2 addressInput = userAddressMapper.toAddressV2Input(address, booking.getTenantId());

        String userUuid = resolutionService.resolveOrCreateUserUuid(
                request.getRequestInfo(),
                booking.getUserUuid(),
                userInput,
                addressInput,
                booking.getTenantId(),
                configuration.isUserAutoCreate());

        Long addressId = resolveAddress(request.getRequestInfo(), booking, userUuid, addressInput);
        if (addressInput != null && addressId == null) {
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                    CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
        }
        booking.setUserUuid(userUuid);
        booking.setAddressId(addressId);

        IdentitySnapshot snapshot = IdentitySnapshot.from(applicant, address, userUuid, addressId);
        if (applicant != null) {
            applicant.setApplicantName(null);
            applicant.setApplicantEmailId(null);
            applicant.setApplicantMobileNo(null);
        }
        if (addressId != null) {
            booking.setAddress(null);
        }
        return snapshot;
    }

    /**
     * Puts the personal details from {@code snapshot} back on the booking returned to the caller.
     * Those values are not written again by the persister.
     *
     * @param booking  booking that was persisted
     * @param snapshot details captured before they were cleared
     */
    public void restoreResponse(VenueBookingDetail booking, IdentitySnapshot snapshot) {
        if (booking == null || snapshot == null) {
            return;
        }
        booking.setUserUuid(snapshot.userUuid());
        booking.setAddressId(snapshot.addressId());
        ApplicantDetail applicant = booking.getApplicantDetail();
        if (applicant != null) {
            applicant.setApplicantName(snapshot.name());
            applicant.setApplicantEmailId(snapshot.email());
            applicant.setApplicantMobileNo(snapshot.mobile());
        }
        booking.setAddress(snapshot.address());
    }

    /**
     * Adds citizen uuids for a plaintext mobile search. Failure leaves the legacy mobile filter in place.
     *
     * @param criteria    search criteria still holding the plaintext mobile
     * @param requestInfo caller context
     */
    public void applyMobileUserFilter(VenueBookingSearchCriteria criteria, RequestInfo requestInfo) {
        if (criteria == null || StringUtils.isBlank(criteria.getMobileNumber())) {
            return;
        }
        try {
            List<String> userUuids = resolutionService.searchUserUuids(
                    requestInfo, criteria.getTenantId(), criteria.getMobileNumber().trim(), null);
            criteria.setUserUuids(userUuids);
        } catch (RuntimeException ex) {
            log.warn("egov-user mobile lookup failed; booking search will use the legacy mobile column only");
        }
    }

    /**
     * Fills name, mobile, email and personal address from one user batch and one address lookup per
     * distinct citizen. Rows egov-user cannot resolve keep their legacy columns.
     *
     * @param bookings    page of bookings already loaded from the module tables
     * @param requestInfo caller context
     */
    public void enrich(List<VenueBookingDetail> bookings, RequestInfo requestInfo) {
        enrich(bookings, requestInfo, false);
    }

    /**
     * Fills citizen details for a search response.
     * Summary search loads names only and does not call the address API.
     *
     * @param bookings    page of bookings already loaded from the module tables
     * @param requestInfo caller context
     * @param summaryOnly when true, skip personal address lookup
     */
    public void enrich(List<VenueBookingDetail> bookings, RequestInfo requestInfo, boolean summaryOnly) {
        if (CollectionUtils.isEmpty(bookings)) {
            return;
        }
        try {
            List<String> userUuids = bookings.stream()
                    .map(VenueBookingDetail::getUserUuid)
                    .filter(StringUtils::isNotBlank)
                    .distinct()
                    .toList();
            Map<String, User> users = resolutionService.fetchUsersMap(requestInfo, userUuids);
            Map<Long, AddressV2> addresses = summaryOnly
                    ? Map.of()
                    : resolutionService.fetchAddressesMap(requestInfo, userUuids);
            for (VenueBookingDetail booking : bookings) {
                applyUser(booking, users.get(booking.getUserUuid()));
                if (!summaryOnly) {
                    applyAddress(booking, addresses);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("egov-user enrichment failed; booking search will return legacy applicant columns");
        }
    }

    private Long resolveAddress(RequestInfo requestInfo,
                                VenueBookingDetail booking,
                                String userUuid,
                                AddressV2 addressInput) {
        if (addressInput == null && booking.getAddressId() == null) {
            return null;
        }
        try {
            return resolutionService.resolveOrCreateAddressId(
                    requestInfo,
                    booking.getAddressId(),
                    userUuid,
                    addressInput,
                    booking.getTenantId(),
                    configuration.isAddressAutoCreate());
        } catch (CustomException ex) {
            if (CommunityHallBookingConstants.INVALID_ADDRESS_ID.equals(ex.getCode())
                    || CommunityHallBookingConstants.ADDRESS_ID_REQUIRED.equals(ex.getCode())) {
                throw ex;
            }
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                    CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
        } catch (RuntimeException ex) {
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                    CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
        }
    }

    private void applyUser(VenueBookingDetail booking, User user) {
        if (StringUtils.isBlank(booking.getUserUuid())) {
            return;
        }
        if (user == null) {
            log.warn("egov-user returned no citizen for bookingId={}; using legacy applicant columns",
                    booking.getBookingId());
            return;
        }
        ApplicantDetail applicant = booking.getApplicantDetail();
        if (applicant == null) {
            applicant = new ApplicantDetail();
            applicant.setBookingId(booking.getBookingId());
            booking.setApplicantDetail(applicant);
        }
        applicant.setApplicantName(user.getName());
        applicant.setApplicantMobileNo(user.getMobileNumber());
        applicant.setApplicantEmailId(user.getEmailId());
    }

    private void applyAddress(VenueBookingDetail booking, Map<Long, AddressV2> addresses) {
        if (booking.getAddressId() == null) {
            return;
        }
        AddressV2 resolved = addresses.get(booking.getAddressId());
        if (resolved == null) {
            log.warn("egov-user returned no address for bookingId={}; using legacy address columns",
                    booking.getBookingId());
            return;
        }
        String legacyDoorNo = booking.getAddress() != null ? booking.getAddress().getDoorNo() : null;
        Address mapped = userAddressMapper.toBookingAddress(resolved);
        mapped.setDoorNo(legacyDoorNo);
        mapped.setApplicantDetailId(booking.getApplicantDetail() != null
                ? booking.getApplicantDetail().getApplicantDetailId() : null);
        booking.setAddress(mapped);
    }

    /**
     * Personal details held only so the create response can still return them after the persister payload is cleared.
     *
     * @param name      applicant name
     * @param email     applicant email
     * @param mobile    applicant mobile
     * @param address   personal address submitted on the request
     * @param userUuid  resolved egov-user uuid
     * @param addressId resolved egov-user address id
     */
    public record IdentitySnapshot(String name, String email, String mobile, Address address,
                                   String userUuid, Long addressId) {

        /**
         * Captures the fields that must not be persisted as copies.
         *
         * @param applicant applicant on the request
         * @param address   personal address on the request
         * @param userUuid  resolved citizen uuid
         * @param addressId resolved address id
         * @return snapshot of those values
         */
        public static IdentitySnapshot from(ApplicantDetail applicant, Address address, String userUuid, Long addressId) {
            if (applicant == null) {
                return new IdentitySnapshot(null, null, null, address, userUuid, addressId);
            }
            return new IdentitySnapshot(
                    applicant.getApplicantName(),
                    applicant.getApplicantEmailId(),
                    applicant.getApplicantMobileNo(),
                    address,
                    userUuid,
                    addressId);
        }
    }
}
