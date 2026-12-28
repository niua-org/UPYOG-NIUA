package org.upyog.rs.service;

import digit.models.coremodels.PaymentRequest;
import org.egov.common.contract.request.RequestInfo;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingDetail;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingRequest;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingSearchCriteria;

import java.util.List;

public interface MobileToiletService {

      public MobileToiletBookingDetail createNewMobileToiletBookingRequest(MobileToiletBookingRequest mobileToiletRequest);

      /**
       * Searches mobile toilet bookings (summary view).
       *
       * @param requestInfo                       the request metadata
       * @param mobileToiletBookingSearchCriteria the search criteria
       * @return list of matching {@link MobileToiletBookingDetail}
       */
      public List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo, MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria);

      /**
       * Searches mobile toilet bookings, optionally enriching full address and decrypted details.
       *
       * @param requestInfo                      the request metadata
       * @param mobileToiletBookingSearchCriteria the search criteria
       * @param detailSearch                     true for {@code /_detailsearch}, false for summary {@code /_search}
       * @return list of matching {@link MobileToiletBookingDetail}
       */
      default List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo,
              MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria, boolean detailSearch) {
          return getMobileToiletBookingDetails(requestInfo, mobileToiletBookingSearchCriteria);
      }

      public Integer getApplicationsCount(MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria, RequestInfo requestInfo);

      public void updateMobileToiletBooking(PaymentRequest paymentRequest, String applicationStatus);

      public MobileToiletBookingDetail updateMobileToiletBooking(MobileToiletBookingRequest mobileToiletRequest, String applicationStatus);


}
