package org.upyog.chb.user.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.user.mapper.UserAddressMapper;
import org.upyog.chb.web.models.Address;
import org.upyog.chb.web.models.ApplicantDetail;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Checks that copied identity is cleared for persistence and legacy rows survive a failed enrichment.
 */
@ExtendWith(MockitoExtension.class)
class BookingIdentityServiceTest {

    @Mock
    private UserIdentityResolutionService resolutionService;
    @Mock
    private CommunityHallBookingConfiguration configuration;

    @InjectMocks
    private BookingIdentityService bookingIdentityService;

    @Test
    void resolveAndStrip_clearsCopiedIdentityAndKeepsBankDetails() {
        UserAddressMapper mapper = new UserAddressMapper();
        bookingIdentityService = new BookingIdentityService(resolutionService, mapper, configuration);
        when(configuration.isUserAutoCreate()).thenReturn(true);
        when(configuration.isAddressAutoCreate()).thenReturn(true);
        when(resolutionService.resolveOrCreateUserUuid(any(), isNull(), any(), any(), eq("pg.citya"), eq(true)))
                .thenReturn("user-1");
        when(resolutionService.resolveOrCreateAddressId(any(), isNull(), eq("user-1"), any(), eq("pg.citya"), eq(true)))
                .thenReturn(88L);

        ApplicantDetail applicant = ApplicantDetail.builder()
                .applicantName("Alice")
                .applicantMobileNo("9876543210")
                .applicantEmailId("alice@example.com")
                .applicantAlternateMobileNo("9999999999")
                .accountNumber("123456789012")
                .build();
        Address address = Address.builder().doorNo("12A").houseNo("44").cityCode("CITYA").pincode("143001").build();
        VenueBookingDetail booking = VenueBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantDetail(applicant)
                .address(address)
                .build();
        VenueBookingRequest request = VenueBookingRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .venueBookingApplication(booking)
                .build();

        BookingIdentityService.IdentitySnapshot snapshot = bookingIdentityService.resolveAndStrip(request);

        assertThat(booking.getUserUuid()).isEqualTo("user-1");
        assertThat(booking.getAddressId()).isEqualTo(88L);
        assertThat(booking.getAddress()).isNull();
        assertThat(applicant.getApplicantName()).isNull();
        assertThat(applicant.getApplicantMobileNo()).isNull();
        assertThat(applicant.getApplicantEmailId()).isNull();
        assertThat(applicant.getApplicantAlternateMobileNo()).isEqualTo("9999999999");
        assertThat(applicant.getAccountNumber()).isEqualTo("123456789012");
        assertThat(snapshot.name()).isEqualTo("Alice");
        assertThat(snapshot.address().getDoorNo()).isEqualTo("12A");
    }

    @Test
    void enrich_keepsLegacyColumnsWhenUserIsMissing() {
        bookingIdentityService = new BookingIdentityService(resolutionService, new UserAddressMapper(), configuration);
        VenueBookingDetail booking = VenueBookingDetail.builder()
                .bookingId("B1")
                .userUuid("missing-user")
                .applicantDetail(ApplicantDetail.builder().applicantName("Legacy Name").applicantMobileNo("enc").build())
                .build();
        when(resolutionService.fetchUsersMap(any(), any())).thenReturn(java.util.Collections.emptyMap());
        when(resolutionService.fetchAddressesMap(any(), any())).thenReturn(java.util.Collections.emptyMap());

        bookingIdentityService.enrich(List.of(booking), RequestInfo.builder().build());

        assertThat(booking.getApplicantDetail().getApplicantName()).isEqualTo("Legacy Name");
        assertThat(booking.getApplicantDetail().getApplicantMobileNo()).isEqualTo("enc");
    }

    @Test
    void enrich_overlaysPersonalDetailsFromOneUserBatch() {
        bookingIdentityService = new BookingIdentityService(resolutionService, new UserAddressMapper(), configuration);
        VenueBookingDetail booking = VenueBookingDetail.builder()
                .bookingId("B1")
                .userUuid("user-1")
                .applicantDetail(ApplicantDetail.builder().applicantAlternateMobileNo("9999999999").build())
                .build();
        when(resolutionService.fetchUsersMap(any(), any())).thenReturn(java.util.Map.of(
                "user-1", User.builder().uuid("user-1").name("Alice").mobileNumber("9876543210").emailId("a@b.c").build()));
        when(resolutionService.fetchAddressesMap(any(), any())).thenReturn(java.util.Collections.emptyMap());

        bookingIdentityService.enrich(List.of(booking), RequestInfo.builder().build());

        assertThat(booking.getApplicantDetail().getApplicantName()).isEqualTo("Alice");
        assertThat(booking.getApplicantDetail().getApplicantMobileNo()).isEqualTo("9876543210");
        assertThat(booking.getApplicantDetail().getApplicantAlternateMobileNo()).isEqualTo("9999999999");
    }

    @Test
    void enrich_summarySkipsAddressLookup() {
        bookingIdentityService = new BookingIdentityService(resolutionService, new UserAddressMapper(), configuration);
        VenueBookingDetail booking = VenueBookingDetail.builder()
                .bookingId("B1")
                .userUuid("user-1")
                .addressId(501L)
                .applicantDetail(ApplicantDetail.builder().applicantName("Legacy").build())
                .build();
        when(resolutionService.fetchUsersMap(any(), any())).thenReturn(java.util.Map.of(
                "user-1", User.builder().uuid("user-1").name("Alice").mobileNumber("9876543210").build()));

        bookingIdentityService.enrich(List.of(booking), RequestInfo.builder().build(), true);

        assertThat(booking.getApplicantDetail().getApplicantName()).isEqualTo("Alice");
        assertThat(booking.getAddress()).isNull();
        verify(resolutionService, never()).fetchAddressesMap(any(), any());
    }
}
