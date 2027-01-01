package org.upyog.rs.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.constant.RequestServiceConstants;
import org.upyog.rs.repository.RequestServiceRepository;
import org.upyog.rs.service.DemandService;
import org.upyog.rs.service.EnrichmentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.upyog.rs.service.EncryptionService;
import org.upyog.rs.service.UserIdentityResolutionService;
import org.upyog.rs.service.UserService;
import org.upyog.rs.service.WaterTankerService;
import org.upyog.rs.service.WorkflowService;
import org.upyog.rs.util.RequestServiceUtil;
import org.upyog.rs.web.models.ApplicantDetail;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingDetail;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingRequest;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.postgresql.util.PGobject;
import org.upyog.rs.web.models.Workflow;
import org.upyog.rs.web.models.workflow.State;

import digit.models.coremodels.PaymentRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class WaterTankerServiceImpl implements WaterTankerService {

	private final EnrichmentService enrichmentService;

	private final RequestServiceRepository requestServiceRepository;

	private final WorkflowService workflowService;

	private final DemandService demandService;

	private final RequestServiceConfiguration config;

	private final UserService userService;

	private final UserIdentityResolutionService userIdentityResolutionService;

	private final EncryptionService encryptionService;

	/**
	 * Creates a new water tanker booking, resolving {@code userUuid} and {@code addressId}
	 * via {@code egov-user} and encrypting sensitive fields before Kafka persistence.
	 *
	 * @param waterTankerRequest the water tanker booking request
	 * @return the created {@link WaterTankerBookingDetail}
	 */
	@Override
	@SuppressWarnings({ "java:S112", "java:S5411" })
	public WaterTankerBookingDetail createNewWaterTankerBookingRequest(WaterTankerBookingRequest waterTankerRequest) {

		log.info("Create water tanker booking for user : {}",
				waterTankerRequest.getRequestInfo().getUserInfo().getUuid());

		WaterTankerBookingDetail inputDetail = waterTankerRequest.getWaterTankerBookingDetail();
		RequestServiceUtil.validateBookingCreateInput(waterTankerRequest.getRequestInfo(),
				inputDetail.getAddressId(), inputDetail.getAddress(), inputDetail.getUserUuid(),
				inputDetail.getApplicantDetail(), inputDetail.getAdditionalInfo());

		enrichmentService.enrichCreateWaterTankerRequest(waterTankerRequest);

		workflowService.updateWorkflowStatus(null, waterTankerRequest);

		// Get the uuid of User from user registry
		String originalAltMobile = waterTankerRequest.getWaterTankerBookingDetail().getAlternateMobileNo();
		Object originalAdditionalInfo = waterTankerRequest.getWaterTankerBookingDetail().getAdditionalInfo();
		try {
			RequestInfo requestInfo = waterTankerRequest.getRequestInfo();
			WaterTankerBookingDetail detail = waterTankerRequest.getWaterTankerBookingDetail();
			ApplicantDetail applicantDetail = detail.getApplicantDetail();
			String tenantId = detail.getTenantId();
			// Resolve citizen UUID and addressId in egov-user, then encrypt sensitive fields before Kafka persistence
			String resolvedUuid = userIdentityResolutionService.resolveUserUuid(
					requestInfo, tenantId, detail.getUserUuid(), applicantDetail);
			detail.setUserUuid(resolvedUuid);
			detail.setApplicantUuid(resolvedUuid);
			Long resolvedAddressId = userIdentityResolutionService.resolveAddressId(
					requestInfo, tenantId, resolvedUuid, detail.getAddressId(), detail.getAddress());
			detail.setAddressId(resolvedAddressId);
			if (detail.getLocalityCode() == null && resolvedAddressId != null) {
				userService.enrichBookingWithUserDetails(detail,
						WaterTankerBookingSearchCriteria.builder().tenantId(tenantId).build());
				if (detail.getAddress() != null && detail.getAddress().getLocality() != null) {
					detail.setLocalityCode(detail.getAddress().getLocality());
				}
			}
			if (detail.getAlternateMobileNo() != null) {
				detail.setAlternateMobileNo(String.valueOf(encryptionService.encrypt(detail.getAlternateMobileNo())));
			}
			if (detail.getAdditionalInfo() != null) {
				detail.setAdditionalInfo(encryptionService.encrypt(detail.getAdditionalInfo()));
			}
		} catch (CustomException e) {
			throw e;
		} catch (Exception e) {
			log.error("Error fetching or creating user: " + e.getMessage(), e);
			throw new CustomException(RequestServiceConstants.ERR_USER_RESOLUTION_FAILED,
					"Failed to fetch/create user: " + e.getMessage());
		}

		// Strip plaintext applicantDetail/address PII from Kafka payload (references only)
		waterTankerRequest.getWaterTankerBookingDetail().setApplicantDetail(null);
		waterTankerRequest.getWaterTankerBookingDetail().setAddress(null);

		requestServiceRepository.saveWaterTankerBooking(waterTankerRequest);

		// Clear raw ciphertext from the create response
		waterTankerRequest.getWaterTankerBookingDetail().setAlternateMobileNo(originalAltMobile);
		waterTankerRequest.getWaterTankerBookingDetail().setAdditionalInfo(originalAdditionalInfo);

		return waterTankerRequest.getWaterTankerBookingDetail();
	}

	/**
	 * Searches water tanker bookings (summary view).
	 *
	 * @param requestInfo                      the request metadata
	 * @param waterTankerBookingSearchCriteria the search criteria
	 * @return list of matching {@link WaterTankerBookingDetail}
	 */
	@Override
	@SuppressWarnings("java:S5411")
	public List<WaterTankerBookingDetail> getWaterTankerBookingDetails(RequestInfo requestInfo,
			WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria) {
		return getWaterTankerBookingDetails(requestInfo, waterTankerBookingSearchCriteria, false);
	}

	/**
	 * Searches water tanker bookings, optionally enriching user/address details and decrypting sensitive fields.
	 *
	 * @param requestInfo                      the request metadata
	 * @param waterTankerBookingSearchCriteria the search criteria
	 * @param detailSearch                     {@code true} for {@code /_detailsearch}, {@code false} for summary
	 * @return list of matching {@link WaterTankerBookingDetail}
	 */
	@Override
	@SuppressWarnings("java:S5411")
	public List<WaterTankerBookingDetail> getWaterTankerBookingDetails(RequestInfo requestInfo,
			WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria, boolean detailSearch) {
		if (requestInfo == null || requestInfo.getUserInfo() == null
				|| !StringUtils.isNotBlank(requestInfo.getUserInfo().getType())) {
			throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
		}
		String callerType = requestInfo.getUserInfo().getType();
		if (!applySearchScoping(requestInfo, waterTankerBookingSearchCriteria)) {
			return new ArrayList<>();
		}

		/*
		 * Retrieve WT booking details from the repository based on search criteria and
		 * and give the data already retrieved to the repository layer
		 */
		List<WaterTankerBookingDetail> applications = requestServiceRepository
				.getWaterTankerBookingDetails(waterTankerBookingSearchCriteria);

		/**
		 * Check if the retrieved list is empty using Spring's CollectionUtils Prevents
		 * potential null pointer exceptions by returning an empty list Ensures
		 * consistent return type and prevents calling methods from handling null
		 */
		if (CollectionUtils.isEmpty(applications)) {
			return new ArrayList<>();
		}
		if (!detailSearch) {
			boolean isEmployee = !RequestServiceConstants.CITIZEN.equalsIgnoreCase(callerType);
			List<WaterTankerBookingDetail> summaries = new ArrayList<>(applications.size());
			for (WaterTankerBookingDetail b : applications) {
				userService.enrichBookingWithUserDetails(b, waterTankerBookingSearchCriteria);
				String mobile = b.getMobileNumber();
				if (isEmployee && mobile != null && mobile.length() > 4) {
					mobile = "*".repeat(mobile.length() - 4) + mobile.substring(mobile.length() - 4);
				}
				summaries.add(WaterTankerBookingDetail.builder()
						.tenantId(b.getTenantId())
						.bookingNo(b.getBookingNo())
						.mobileNumber(mobile)
						.localityCode(b.getLocalityCode())
						.bookingStatus(b.getBookingStatus())
						.applicantDetail(b.getApplicantDetail() != null
								? ApplicantDetail.builder().name(b.getApplicantDetail().getName()).build()
								: null)
						.build());
			}
			return summaries;
		}

		// Enrich each booking with user details and decrypt sensitive fields
			List<String> ciphertexts = new ArrayList<>();
			for (WaterTankerBookingDetail booking : applications) {
				userService.enrichBookingWithUserDetails(booking, waterTankerBookingSearchCriteria);
				if (booking.getAlternateMobileNo() != null) {
					ciphertexts.add(booking.getAlternateMobileNo());
				}
				if (booking.getAdditionalInfo() != null) {
					Object rawAdditionalInfo = booking.getAdditionalInfo();
					String rawStr = rawAdditionalInfo instanceof PGobject pgObj
							? pgObj.getValue()
							: String.valueOf(rawAdditionalInfo);
					if (rawStr != null) {
						if (rawStr.length() >= 2 && rawStr.startsWith("\"") && rawStr.endsWith("\"")) {
							rawStr = rawStr.substring(1, rawStr.length() - 1);
						}
						ciphertexts.add(rawStr);
					}
				}
			}
			if (!ciphertexts.isEmpty()) {
				List<String> decrypted = encryptionService.decryptBatch(ciphertexts);
				int idx = 0;
				ObjectMapper mapper = new ObjectMapper();
				for (WaterTankerBookingDetail booking : applications) {
					if (booking.getAlternateMobileNo() != null && idx < decrypted.size()) {
						booking.setAlternateMobileNo(decrypted.get(idx++));
					}
					if (booking.getAdditionalInfo() != null && idx < decrypted.size()) {
						String decryptedInfo = decrypted.get(idx++);
						try {
							booking.setAdditionalInfo(mapper.readTree(decryptedInfo));
						} catch (Exception e) {
							booking.setAdditionalInfo(decryptedInfo);
						}
					}
				}
			}
		// Return retrieved application
		return applications;
	}

	/**
	 * Returns the total count of water tanker bookings matching the search criteria for the caller.
	 *
	 * @param waterTankerBookingSearchCriteria the search criteria
	 * @param requestInfo                      the request metadata
	 * @return matching booking count
	 */
	@Override
	public Integer getApplicationsCount(WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria,
			RequestInfo requestInfo) {
		if (requestInfo == null || requestInfo.getUserInfo() == null
				|| !StringUtils.isNotBlank(requestInfo.getUserInfo().getType())) {
			throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
		}
		if (!applySearchScoping(requestInfo, waterTankerBookingSearchCriteria)) {
			return 0;
		}
		waterTankerBookingSearchCriteria.setCountCall(true);
		Integer bookingCount = 0;

		waterTankerBookingSearchCriteria = addCreatedByMeToCriteria(waterTankerBookingSearchCriteria, requestInfo);
		bookingCount = requestServiceRepository.getApplicationsCount(waterTankerBookingSearchCriteria);

		return bookingCount;
	}

	private boolean applySearchScoping(RequestInfo requestInfo, WaterTankerBookingSearchCriteria criteria) {
		String callerType = requestInfo.getUserInfo().getType();
		if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(callerType)) {
			if (criteria.getMobileNumber() != null && !criteria.getMobileNumber().isEmpty()) {
				throw new CustomException("UNAUTHORIZED_SEARCH_PARAM",
						"Citizen callers cannot search by mobileNumber");
			}
			criteria.setUserUuids(Collections.singletonList(requestInfo.getUserInfo().getUuid()));
		} else if (criteria.getMobileNumber() != null) {
			List<String> resolvedUuids = userIdentityResolutionService.searchUserUuidsByMobile(
					requestInfo, criteria.getTenantId(), criteria.getMobileNumber());
			criteria.setMobileNumber(null);
			if (CollectionUtils.isEmpty(resolvedUuids)) {
				return false;
			}
			criteria.setUserUuids(resolvedUuids);
		}
		return true;
	}

	private WaterTankerBookingSearchCriteria addCreatedByMeToCriteria(WaterTankerBookingSearchCriteria criteria,
			RequestInfo requestInfo) {
		if (requestInfo.getUserInfo() == null) {
			log.info("Request info is null returning criteira");
			return criteria;
		}
		List<String> roles = new ArrayList<>();
		for (Role role : requestInfo.getUserInfo().getRoles()) {
			roles.add(role.getCode());
		}
		log.info("user roles for searching : " + roles);
		/**
		 * Citizen can see booking details only booked by him
		 */
		List<String> uuids = new ArrayList<>();
		if (roles.contains(RequestServiceConstants.CITIZEN)
				&& !StringUtils.isEmpty(requestInfo.getUserInfo().getUuid())) {
			uuids.add(requestInfo.getUserInfo().getUuid());
			criteria.setCreatedBy(uuids);
			log.debug("loading data of created and by me" + uuids.toString());
		}
		return criteria;
	}

	/**
	 * Updates a water tanker booking status/workflow (employee-only).
	 *
	 * @param waterTankerRequest the water tanker update request
	 * @param applicationStatus  optional application status
	 * @return the updated {@link WaterTankerBookingDetail}
	 */
	@Override
	public WaterTankerBookingDetail updateWaterTankerBooking(WaterTankerBookingRequest waterTankerRequest,
			String applicationStatus) {
		// Enforce employee-only status updates on /_update (fail closed if caller is missing)
		if (waterTankerRequest.getRequestInfo() == null
				|| waterTankerRequest.getRequestInfo().getUserInfo() == null
				|| !StringUtils.isNotBlank(
						waterTankerRequest.getRequestInfo().getUserInfo().getType())) {
			throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
		}
		if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(
						waterTankerRequest.getRequestInfo().getUserInfo().getType())) {
			Workflow workflow = waterTankerRequest.getWaterTankerBookingDetail().getWorkflow();
			String action = workflow != null ? workflow.getAction() : null;
			if (!RequestServiceConstants.WF_ACTION_PAY.equalsIgnoreCase(action)
					&& !RequestServiceConstants.WF_ACTION_SUBMIT_FEEDBACK_UPDATE.equalsIgnoreCase(action)) {
				throw new CustomException(RequestServiceConstants.ERR_UNAUTHORIZED_UPDATE,
						"Citizens are only authorized to perform PAY or SUBMIT_FEEDBACK actions");
			}
		}
		String bookingNo = waterTankerRequest.getWaterTankerBookingDetail().getBookingNo();
		log.info("Updating booking for booking no: {}", bookingNo);

		if (bookingNo == null) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}

		// If no payment request, update workflow status and process booking request
		if (waterTankerRequest.getWaterTankerBookingDetail().getWorkflow() != null) {
			State state = workflowService.updateWorkflowStatus(null, waterTankerRequest);
			enrichmentService.enrichWaterTankerBookingUponUpdate(state.getApplicationStatus(), waterTankerRequest);

			// If action is APPROVE, create demand
			if (RequestServiceConstants.ACTION_APPROVE
					.equals(waterTankerRequest.getWaterTankerBookingDetail().getWorkflow().getAction())) {
				demandService.createDemand(waterTankerRequest);
			}
		}

		log.info("Payment request is null, updating water tanker booking without payment");
		// If no payment request, just update the water tanker booking request
		requestServiceRepository.updateWaterTankerBooking(waterTankerRequest);

		Workflow workflow = waterTankerRequest.getWaterTankerBookingDetail().getWorkflow();

		if (workflow != null && waterTankerRequest.getWaterTankerBookingDetail().getWorkflow().getAction()
				.equalsIgnoreCase(RequestServiceConstants.WF_ACTION_SUBMIT_FEEDBACK)) {
			log.info("Processing feedback submission for booking no: {}", bookingNo);
			handleRSSubmitFeeback(waterTankerRequest);
		}

		if (workflow != null && waterTankerRequest.getWaterTankerBookingDetail().getWorkflow().getAction()
				.equalsIgnoreCase(RequestServiceConstants.WF_ACTION_REJECTED_BY_VENDOR)) {
			log.info("Processing rejection by vendor for booking no: {}", bookingNo);
			handleRejectedByVendor(waterTankerRequest);
		}

		return waterTankerRequest.getWaterTankerBookingDetail();
	}

	@Override
	public void updateWaterTankerBooking(PaymentRequest paymentRequest, String applicationStatus) {
		log.info("Payment request: {}", paymentRequest);
		// Handle the payment request and update the water tanker booking if applicable
		WaterTankerBookingDetail waterTankerDetail=null;
		if (paymentRequest != null) {
			try {
				String consumerCode = paymentRequest.getPayment().getPaymentDetails().get(0).getBill().getConsumerCode();
				waterTankerDetail = requestServiceRepository
						.getWaterTankerBookingDetails(
								WaterTankerBookingSearchCriteria.builder().bookingNo(consumerCode).build())
						.stream().findFirst().orElse(null);
				log.info("Water tanker booking detail: {}", waterTankerDetail);
				log.info("Consumer code: {}", consumerCode);
				if (waterTankerDetail == null) {
					log.info("Application not found in consumer class while updating status");
				} else{
					// Update the booking details
					waterTankerDetail.getAuditDetails()
							.setLastModifiedBy(paymentRequest.getRequestInfo().getUserInfo().getUuid());
					waterTankerDetail.getAuditDetails().setLastModifiedTime(System.currentTimeMillis());
					waterTankerDetail.setBookingStatus(applicationStatus);
					waterTankerDetail.setPaymentDate(System.currentTimeMillis());

					log.info("Water tanker detail after updating booking status: {}", waterTankerDetail);

					// Update water tanker booking request
					WaterTankerBookingRequest updatedWaterTankerRequest = WaterTankerBookingRequest.builder()
							.requestInfo(paymentRequest.getRequestInfo()).waterTankerBookingDetail(waterTankerDetail).build();

					log.info("Water Tanker Request to update application status in consumer: {}", updatedWaterTankerRequest);
					requestServiceRepository.updateWaterTankerBooking(updatedWaterTankerRequest);
				}
			}
			catch (Exception e) {
				log.error("Error while updating water tanker booking: {}", e.getMessage(), e);
				throw new CustomException("UPDATE_FAILED", "Failed to update water tanker booking");
			}

		}
		log.info("final object {}", waterTankerDetail);
	}

	private void handleRSSubmitFeeback(WaterTankerBookingRequest waterTankerRequest) {
		log.info("Handling water tanker Submit Feedback for request: {}", waterTankerRequest);
		User citizen = waterTankerRequest.getRequestInfo().getUserInfo();
		if (!citizen.getUuid().equalsIgnoreCase(waterTankerRequest.getRequestInfo().getUserInfo().getUuid())) {
			throw new CustomException("Rating Error", " Only owner of the application can submit the feedback !.");
		}
		if (waterTankerRequest.getWaterTankerBookingDetail().getWorkflow().getRating() == null) {
			throw new CustomException("Rating Error", " Rating has to be provided!");
		} else if (config.getAverageRatingCommentMandatory() != null
				&& Integer.parseInt(config.getAverageRatingCommentMandatory()) > waterTankerRequest
						.getWaterTankerBookingDetail().getWorkflow().getRating()) {

			throw new CustomException("Rating Error", " Comment mandatory for rating "
					+ waterTankerRequest.getWaterTankerBookingDetail().getWorkflow().getRating());
		}

	}

	private void handleRejectedByVendor(WaterTankerBookingRequest waterTankerRequest) {
		log.info("Handling rejected by vendor for request: {}", waterTankerRequest);
		WaterTankerBookingDetail tankerRequest = waterTankerRequest.getWaterTankerBookingDetail();
		tankerRequest.setVendorId(null);

		Workflow workflow = tankerRequest.getWorkflow();
		if ((StringUtils.isBlank(workflow.getComments()))) {
			throw new CustomException("", " Comment is mandatory to reject the request for vendor.");
		}
	}

}
