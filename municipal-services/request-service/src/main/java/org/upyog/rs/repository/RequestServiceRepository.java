package org.upyog.rs.repository;

import java.util.List;

import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingDetail;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingRequest;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingSearchCriteria;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingDetail;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingRequest;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;

/**
 * Repository interface for persisting and querying water tanker and mobile toilet bookings.
 */
public interface RequestServiceRepository {

	/**
	 * Publishes a water tanker booking create request for asynchronous persistence.
	 *
	 * @param waterTankerRequest booking creation request
	 */
	void saveWaterTankerBooking(WaterTankerBookingRequest waterTankerRequest);

	/**
	 * Queries water tanker booking details matching the given search criteria.
	 *
	 * @param waterTankerBookingSearchCriteria search filters and pagination parameters
	 * @return list of matching water tanker bookings
	 */
	List<WaterTankerBookingDetail> getWaterTankerBookingDetails(WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria);

	/**
	 * Returns the total count of water tanker bookings matching the given criteria.
	 *
	 * @param criteria search filters
	 * @return matching booking count
	 */
	Integer getApplicationsCount(WaterTankerBookingSearchCriteria criteria);

	/**
	 * Publishes a water tanker booking update request for asynchronous persistence.
	 *
	 * @param waterTankerRequest booking update request
	 */
	void updateWaterTankerBooking(WaterTankerBookingRequest waterTankerRequest);

	/**
	 * Publishes a mobile toilet booking create request for asynchronous persistence.
	 *
	 * @param mobileToiletRequest booking creation request
	 */
	void saveMobileToiletBooking(MobileToiletBookingRequest mobileToiletRequest);

	/**
	 * Queries mobile toilet booking details matching the given search criteria.
	 *
	 * @param mobileToiletBookingSearchCriteria search filters and pagination parameters
	 * @return list of matching mobile toilet bookings
	 */
	List<MobileToiletBookingDetail> getMobileToiletBookingDetails(MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria);

	/**
	 * Returns the total count of mobile toilet bookings matching the given criteria.
	 *
	 * @param criteria search filters
	 * @return matching booking count
	 */
	Integer getApplicationsCount(MobileToiletBookingSearchCriteria criteria);

	/**
	 * Publishes a mobile toilet booking update request for asynchronous persistence.
	 *
	 * @param mobileToiletRequest booking update request
	 */
	void updateMobileToiletBooking(MobileToiletBookingRequest mobileToiletRequest);

}
