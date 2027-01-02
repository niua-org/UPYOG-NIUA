package org.upyog.chb.service.impl;


import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.validation.Valid;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.enums.BookingStatusEnum;
import org.upyog.chb.repository.CommunityHallBookingRepository;
import org.upyog.chb.service.BookingTimerService;
import org.upyog.chb.service.CHBEncryptionService;
import org.upyog.chb.service.CommunityHallBookingService;
import org.upyog.chb.service.DemandService;
import org.upyog.chb.service.EnrichmentService;
import org.upyog.chb.service.WorkflowService;
import org.upyog.chb.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.user.model.UserV2;
import org.upyog.chb.user.service.UserIdentityResolutionService;
import org.upyog.chb.util.CommunityHallBookingUtil;
import org.upyog.chb.util.MdmsUtil;
import org.upyog.chb.validator.CommunityHallBookingValidator;
import org.upyog.chb.web.models.ApplicantDetail;
import org.upyog.chb.web.models.BookingPaymentTimerDetails;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;
import org.upyog.chb.web.models.VenueBookingSearchCriteria;
import org.upyog.chb.web.models.VenueSlotAvailabilityDetail;
import org.upyog.chb.web.models.VenueSlotAvailabilityResponse;
import org.upyog.chb.web.models.VenueSlotSearchCriteria;
import org.upyog.chb.web.models.workflow.State;

import com.fasterxml.jackson.databind.ObjectMapper;

import digit.models.coremodels.PaymentDetail;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

/**
 * This class implements the CommunityHallBookingService interface and provides
 * the business logic for the Community Hall Booking module.
 */
@Service
@Slf4j
public class CommunityHallBookingServiceImpl implements CommunityHallBookingService {

	private final CommunityHallBookingRepository bookingRepository;
	private final CommunityHallBookingValidator hallBookingValidator;
	private final WorkflowService workflowService;
	private final EnrichmentService enrichmentService;
	private final DemandService demandService;
	private final MdmsUtil mdmsUtil;
	private final CHBEncryptionService encryptionService;
	private final BookingTimerService bookingTimerService;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;
	private final ObjectMapper objectMapper;

	public CommunityHallBookingServiceImpl(CommunityHallBookingRepository bookingRepository,
			CommunityHallBookingValidator hallBookingValidator, WorkflowService workflowService,
			EnrichmentService enrichmentService, DemandService demandService, MdmsUtil mdmsUtil,
			CHBEncryptionService encryptionService, BookingTimerService bookingTimerService,
			UserIdentityResolutionService userIdentityResolutionService,
			UserAddressMapper userAddressMapper,
			ObjectMapper objectMapper) {
		this.bookingRepository = bookingRepository;
		this.hallBookingValidator = hallBookingValidator;
		this.workflowService = workflowService;
		this.enrichmentService = enrichmentService;
		this.demandService = demandService;
		this.mdmsUtil = mdmsUtil;
		this.encryptionService = encryptionService;
		this.bookingTimerService = bookingTimerService;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
		this.objectMapper = objectMapper;
	}
	
	@Override
	public VenueBookingDetail createBooking(@Valid VenueBookingRequest venueBookingRequest) {
		log.info("Create community hall booking for user : "
				+ venueBookingRequest.getRequestInfo().getUserInfo().getUuid());
		if (venueBookingRequest.getVenueBookingApplication().getTenantId().split("\\.").length == 1) {
			throw new CustomException(CommunityHallBookingConstants.INVALID_TENANT,
					"Please provide valid tenant id for booking creation");
		}

		Object mdmsData = mdmsUtil.mDMSCall(venueBookingRequest.getRequestInfo(), venueBookingRequest.getVenueBookingApplication().getTenantId());

		Object venueTypeMasterData = mdmsUtil.mDMSCall(venueBookingRequest.getRequestInfo(), venueBookingRequest.getVenueBookingApplication().getTenantId());
		hallBookingValidator.validateCreate(venueBookingRequest, mdmsData,venueTypeMasterData);
		enrichmentService.enrichCreateBookingRequest(venueBookingRequest);

		VenueBookingDetail app = venueBookingRequest.getVenueBookingApplication();
		ApplicantDetail originalApplicant = app.getApplicantDetail();
		if (StringUtils.isNotBlank(app.getAlternateMobileNo())) {
			app.setAlternateMobileNo(encryptionService.encrypt(app.getAlternateMobileNo(), app.getTenantId()));
		}
		if (app.getApplicantDetail() != null) {
			String bankDetailsJson = serializeBankDetails(app.getApplicantDetail());
			if (bankDetailsJson != null) {
				app.setAdditionalInfo(encryptionService.encrypt(bankDetailsJson, app.getTenantId()));
			}
		}

		demandService.createDemand(venueBookingRequest, true);

		if (app.getApplicantDetail() != null) {
			encryptionService.encryptObject(venueBookingRequest);
		}
		bookingRepository.saveCommunityHallBooking(venueBookingRequest);
		app.setAlternateMobileNo(null);
		app.setAdditionalInfo(null);
		app.setApplicantDetail(originalApplicant);
		if (app.getApplicantDetail() == null || app.getAddress() == null) {
			enrichBookingsWithUsers(venueBookingRequest.getRequestInfo(),
					Collections.singletonList(app), app.getTenantId(), true);
			if (originalApplicant != null) {
				mergeMissingApplicantFields(app, originalApplicant);
			}
		}
		bookingRepository.updateTimerBookingId(
				app.getBookingId(),
				app.getBookingNo(),
				app.getDraftId());
		app.setTimerValue(bookingTimerService
				.getRemainingTimerValue(app.getBookingId()));

		return app;
	}
	
	@Override
	public VenueBookingDetail createInitBooking(
			@Valid VenueBookingRequest venueBookingRequest) {
		log.info("Create community hall temp booking for user : "
				+ venueBookingRequest.getRequestInfo().getUserInfo().getUuid());
		bookingRepository.saveCommunityHallBookingInit(venueBookingRequest);
		return null;
	}

	/**
	 * Retrieves summary booking listings matching the given search criteria.
	 * Citizen callers are scoped to their own bookings (including on-behalf and legacy rows).
	 * Enriches summary applicant identity from {@code egov-user} and retains {@code bookingSlotDetails}
	 * for list views.
	 *
	 * @param bookingSearchCriteria search filters supplied by the caller
	 * @param info                  request metadata containing caller identity and roles
	 * @return list of summary {@link VenueBookingDetail} records
	 */
	@Override
	public List<VenueBookingDetail> getBookingDetails(VenueBookingSearchCriteria bookingSearchCriteria,
			RequestInfo info) {
		hallBookingValidator.validateSearch(info, bookingSearchCriteria);
		bookingSearchCriteria = scopeCriteriaForCaller(bookingSearchCriteria, info);

		if (StringUtils.isNotBlank(bookingSearchCriteria.getMobileNumber())
				&& CollectionUtils.isEmpty(bookingSearchCriteria.getUserUuids())) {
			List<String> resolvedUuids = userIdentityResolutionService.findUserUuidsByMobile(
					info, bookingSearchCriteria.getMobileNumber(), bookingSearchCriteria.getTenantId());
			if (resolvedUuids.isEmpty()) {
				return new ArrayList<>();
			}
			bookingSearchCriteria.setUserUuids(resolvedUuids);
		}

		log.info("loading summary bookings based on criteria: {}", bookingSearchCriteria);
		List<VenueBookingDetail> bookingDetails = bookingRepository.getBookingDetails(bookingSearchCriteria);
		if (CollectionUtils.isEmpty(bookingDetails)) {
			return bookingDetails;
		}
		enrichBookingsWithUsers(info, bookingDetails, bookingSearchCriteria.getTenantId(), false);
		return bookingDetails.stream().map(this::toSummaryBooking).collect(Collectors.toList());
	}

	/**
	 * Retrieves full booking details (including address, decrypted alternate mobile, and bank details)
	 * for the specified {@code bookingNo} or {@code bookingIds}.
	 * Enforces {@link CommunityHallBookingValidator#validateSearch} and caller scoping.
	 *
	 * @param bookingSearchCriteria search criteria requiring {@code bookingNo} or {@code bookingIds}
	 * @param info                  request metadata containing caller identity and roles
	 * @return list of fully enriched {@link VenueBookingDetail} records
	 */
	@Override
	public List<VenueBookingDetail> getBookingDetailsFull(VenueBookingSearchCriteria bookingSearchCriteria,
			RequestInfo info) {
		if (bookingSearchCriteria == null
				|| (StringUtils.isBlank(bookingSearchCriteria.getBookingNo())
						&& CollectionUtils.isEmpty(bookingSearchCriteria.getBookingIds()))) {
			throw new CustomException(CommunityHallBookingConstants.INVALID_SEARCH,
					CommunityHallBookingConstants.DETAIL_SEARCH_CRITERIA_REQUIRED_MESSAGE);
		}
		hallBookingValidator.validateSearch(info, bookingSearchCriteria);
		bookingSearchCriteria = scopeCriteriaForCaller(bookingSearchCriteria, info);

		if (StringUtils.isNotBlank(bookingSearchCriteria.getMobileNumber())
				&& CollectionUtils.isEmpty(bookingSearchCriteria.getUserUuids())) {
			List<String> resolvedUuids = userIdentityResolutionService.findUserUuidsByMobile(
					info, bookingSearchCriteria.getMobileNumber(), bookingSearchCriteria.getTenantId());
			if (resolvedUuids.isEmpty()) {
				return new ArrayList<>();
			}
			bookingSearchCriteria.setUserUuids(resolvedUuids);
		}

		List<VenueBookingDetail> bookingDetails = bookingRepository.getBookingDetails(bookingSearchCriteria);
		if (CollectionUtils.isEmpty(bookingDetails)) {
			return new ArrayList<>();
		}
		enrichBookingsWithUsers(info, bookingDetails, bookingSearchCriteria.getTenantId(), true);
		return bookingDetails;
	}

	private VenueBookingDetail toSummaryBooking(VenueBookingDetail app) {
		ApplicantDetail summaryApplicant = null;
		if (app.getApplicantDetail() != null) {
			summaryApplicant = ApplicantDetail.builder()
					.applicantName(app.getApplicantDetail().getApplicantName())
					.applicantMobileNo(app.getApplicantDetail().getApplicantMobileNo())
					.build();
		}
		return VenueBookingDetail.builder()
				.bookingId(app.getBookingId())
				.bookingNo(app.getBookingNo())
				.tenantId(app.getTenantId())
				.venueCode(app.getVenueCode())
				.venueType(app.getVenueType())
				.bookingStatus(app.getBookingStatus())
				.applicationDate(app.getApplicationDate())
				.bookingSlotDetails(app.getBookingSlotDetails())
				.applicantDetail(summaryApplicant)
				.build();
	}

	private void enrichBookingsWithUsers(RequestInfo requestInfo, List<VenueBookingDetail> bookings,
			String tenantId, boolean includeDetails) {
		Set<String> userUuids = bookings.stream()
				.map(VenueBookingDetail::getUserUuid)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toSet());
		if (userUuids.isEmpty()) {
			return;
		}
		String effectiveTenantId = StringUtils.isNotBlank(tenantId) ? tenantId : bookings.get(0).getTenantId();
		try {
			Map<String, UserV2> usersByUuid = userIdentityResolutionService.fetchUsersByUuids(
					requestInfo, userUuids, effectiveTenantId);
			Map<Long, AddressV2> addressesById = includeDetails
					? userIdentityResolutionService.fetchAddressesByUuids(requestInfo, userUuids, effectiveTenantId)
					: Collections.emptyMap();

			for (VenueBookingDetail app : bookings) {
				if (StringUtils.isNotBlank(app.getUserUuid())) {
					UserV2 user = usersByUuid.get(app.getUserUuid());
					if (user != null) {
						app.setApplicantDetail(userAddressMapper.toApplicantDetail(app.getBookingId(), user));
					}
				}
				if (includeDetails && app.getAddressId() != null) {
					AddressV2 addr = addressesById.get(app.getAddressId());
					if (addr == null) {
						addr = userIdentityResolutionService.fetchAddressById(
								requestInfo, app.getAddressId(), effectiveTenantId);
					}
					if (addr != null) {
						app.setAddress(userAddressMapper.toChbAddress(addr));
					}
				}
			}
			if (!includeDetails) {
				return;
			}
			decryptAdditionalDetails(bookings);
		} catch (Exception ex) {
			log.warn("Failed to batch-enrich CHB bookings from egov-user: {}", ex.getMessage());
			for (VenueBookingDetail app : bookings) {
				app.setAlternateMobileNo(null);
				app.setAdditionalInfo(null);
			}
		}
	}

	private void decryptAdditionalDetails(List<VenueBookingDetail> bookings) {
		List<String> ciphers = new ArrayList<>();
		for (VenueBookingDetail app : bookings) {
			if (StringUtils.isNotBlank(app.getAlternateMobileNo())) {
				ciphers.add(app.getAlternateMobileNo());
			}
			if (app.getAdditionalInfo() instanceof String cipher && StringUtils.isNotBlank(cipher)) {
				String rawCipher = cipher;
				if (rawCipher.startsWith("\"") && rawCipher.endsWith("\"")) {
					try {
						rawCipher = objectMapper.readValue(rawCipher, String.class);
					} catch (Exception ignored) {
					}
				}
				ciphers.add(rawCipher);
			}
		}
		if (ciphers.isEmpty()) {
			return;
		}
		List<String> decrypted = encryptionService.decryptBatch(ciphers);
		int idx = 0;
		for (VenueBookingDetail app : bookings) {
			if (StringUtils.isNotBlank(app.getAlternateMobileNo())) {
				app.setAlternateMobileNo(idx < decrypted.size() ? decrypted.get(idx++) : null);
			}
			if (app.getAdditionalInfo() instanceof String cipher && StringUtils.isNotBlank(cipher)) {
				String decryptedJson = idx < decrypted.size() ? decrypted.get(idx++) : null;
				if (StringUtils.isNotBlank(decryptedJson)) {
					try {
						ApplicantDetail fallback = objectMapper.readValue(decryptedJson, ApplicantDetail.class);
						mergeMissingApplicantFields(app, fallback);
					} catch (Exception ex) {
						log.warn("Failed to parse decrypted additionalInfo: {}", ex.getMessage());
					}
				}
				app.setAdditionalInfo(null);
			}
		}
	}

	private void mergeMissingApplicantFields(VenueBookingDetail app, ApplicantDetail fallback) {
		if (fallback == null) {
			return;
		}
		if (app.getApplicantDetail() == null) {
			app.setApplicantDetail(fallback);
			return;
		}
		ApplicantDetail target = app.getApplicantDetail();
		if (StringUtils.isBlank(target.getApplicantName())) {
			target.setApplicantName(fallback.getApplicantName());
		}
		if (StringUtils.isBlank(target.getApplicantMobileNo())) {
			target.setApplicantMobileNo(fallback.getApplicantMobileNo());
		}
		if (StringUtils.isBlank(target.getApplicantEmailId())) {
			target.setApplicantEmailId(fallback.getApplicantEmailId());
		}
		if (StringUtils.isBlank(target.getApplicantAlternateMobileNo())) {
			target.setApplicantAlternateMobileNo(fallback.getApplicantAlternateMobileNo());
		}
		if (StringUtils.isBlank(target.getAccountNumber())) {
			target.setAccountNumber(fallback.getAccountNumber());
		}
		if (StringUtils.isBlank(target.getIfscCode())) {
			target.setIfscCode(fallback.getIfscCode());
		}
		if (StringUtils.isBlank(target.getBankName())) {
			target.setBankName(fallback.getBankName());
		}
		if (StringUtils.isBlank(target.getBankBranchName())) {
			target.setBankBranchName(fallback.getBankBranchName());
		}
		if (StringUtils.isBlank(target.getAccountHolderName())) {
			target.setAccountHolderName(fallback.getAccountHolderName());
		}
		if (StringUtils.isBlank(target.getRefundType())) {
			target.setRefundType(fallback.getRefundType());
		}
		if (StringUtils.isBlank(target.getRefundStatus())) {
			target.setRefundStatus(fallback.getRefundStatus());
		}
	}

	private String serializeBankDetails(ApplicantDetail applicant) {
		ApplicantDetail bankOnly = ApplicantDetail.builder()
				.accountNumber(applicant.getAccountNumber())
				.ifscCode(applicant.getIfscCode())
				.bankName(applicant.getBankName())
				.bankBranchName(applicant.getBankBranchName())
				.accountHolderName(applicant.getAccountHolderName())
				.refundType(applicant.getRefundType())
				.refundStatus(applicant.getRefundStatus())
				.build();
		boolean hasAnyField = StringUtils.isNotBlank(bankOnly.getAccountNumber())
				|| StringUtils.isNotBlank(bankOnly.getIfscCode())
				|| StringUtils.isNotBlank(bankOnly.getBankName())
				|| StringUtils.isNotBlank(bankOnly.getBankBranchName())
				|| StringUtils.isNotBlank(bankOnly.getAccountHolderName())
				|| StringUtils.isNotBlank(bankOnly.getRefundType())
				|| StringUtils.isNotBlank(bankOnly.getRefundStatus());
		if (!hasAnyField) {
			return null;
		}
		try {
			return objectMapper.writeValueAsString(bankOnly);
		} catch (Exception ex) {
			throw new CustomException("CHB_ENCRYPTION_FAILED",
					"Failed to serialize applicant bank details for encryption: " + ex.getMessage());
		}
	}

	private VenueBookingSearchCriteria scopeCriteriaForCaller(VenueBookingSearchCriteria criteria, RequestInfo info) {
		// Clear internal fields that may have been bound from query params via @ModelAttribute
		criteria.setUserUuid(null);
		criteria.setUserUuids(null);
		criteria.setCreatedBy(null);

		if (info == null || info.getUserInfo() == null) {
			return criteria;
		}
		boolean isCitizen = CommunityHallBookingConstants.CITIZEN.equalsIgnoreCase(info.getUserInfo().getType());
		if (!isCitizen && info.getUserInfo().getRoles() != null) {
			isCitizen = info.getUserInfo().getRoles().stream()
					.filter(r -> r != null && StringUtils.isNotBlank(r.getCode()))
					.anyMatch(r -> CommunityHallBookingConstants.CITIZEN.equalsIgnoreCase(r.getCode()))
					&& !CommunityHallBookingConstants.EMPLOYEE.equalsIgnoreCase(info.getUserInfo().getType());
		}
		if (isCitizen) {
			String callerUuid = info.getUserInfo().getUuid();
			if (StringUtils.isBlank(callerUuid)) {
				throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
						CommunityHallBookingConstants.CALLER_USER_INFO_REQUIRED_MESSAGE);
			}
			criteria.setUserUuid(callerUuid.trim());
			criteria.setMobileNumber(null);
		}
		return criteria;
	}
	
	
	@Override
	public Integer getBookingCount(@Valid VenueBookingSearchCriteria criteria,
			@NonNull RequestInfo requestInfo) {
		criteria.setCountCall(true);
		criteria = scopeCriteriaForCaller(criteria, requestInfo);
		if (StringUtils.isNotBlank(criteria.getMobileNumber())
				&& CollectionUtils.isEmpty(criteria.getUserUuids())) {
			List<String> resolvedUuids = userIdentityResolutionService.findUserUuidsByMobile(
					requestInfo, criteria.getMobileNumber(), criteria.getTenantId());
			if (resolvedUuids.isEmpty()) {
				return 0;
			}
			criteria.setUserUuids(resolvedUuids);
		}
		return bookingRepository.getBookingCount(criteria);
	}

	@Override
	public VenueBookingDetail updateBooking(VenueBookingRequest venueBookingRequest,
			PaymentDetail paymentDetail, BookingStatusEnum status) {
		String bookingNo = venueBookingRequest.getVenueBookingApplication().getBookingNo();
		log.info("Updating booking for booking no : " + bookingNo);
		if (bookingNo == null) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}
		VenueBookingSearchCriteria bookingSearchCriteria = VenueBookingSearchCriteria.builder()
				.bookingNo(bookingNo).build();
		List<VenueBookingDetail> bookingDetails = bookingRepository.getBookingDetails(bookingSearchCriteria);
		if (bookingDetails.isEmpty()) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}
		
		hallBookingValidator.validateUpdate(venueBookingRequest.getVenueBookingApplication(), bookingDetails.get(0));

		convertBookingRequest(venueBookingRequest, bookingDetails.get(0));

		
		if (paymentDetail != null) {
			venueBookingRequest.getVenueBookingApplication().setReceiptNo(paymentDetail.getReceiptNumber());
			venueBookingRequest.getVenueBookingApplication().setPaymentDate(paymentDetail.getReceiptDate());
		}
		if (venueBookingRequest.getVenueBookingApplication().getWorkflow()!=null) {
			State state = workflowService.updateWorkflow(venueBookingRequest);
			status = BookingStatusEnum.valueOf(state.getApplicationStatus());
		}
		enrichmentService.enrichUpdateBookingRequest(venueBookingRequest, status);
		bookingRepository.updateBooking(venueBookingRequest);
		VenueBookingDetail updatedApp = venueBookingRequest.getVenueBookingApplication();
		enrichBookingsWithUsers(venueBookingRequest.getRequestInfo(),
				Collections.singletonList(updatedApp), updatedApp.getTenantId(), true);
		if (StringUtils.isBlank(updatedApp.getUserUuid())) {
			updatedApp.setAlternateMobileNo(null);
		}
		updatedApp.setAdditionalInfo(null);
		log.info("fetched booking detail and updated status "
				+ updatedApp.getBookingStatus());
		return updatedApp;
	}
	
	@Transactional
	@Override
	public void updateBookingSynchronously(VenueBookingRequest venueBookingRequest,
			PaymentDetail paymentDetail, BookingStatusEnum status, boolean deleteBookingTimer) {
		String bookingNo = venueBookingRequest.getVenueBookingApplication().getBookingNo();
		log.info("Updating booking synchronously for booking no : " + bookingNo);
		if (bookingNo == null) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}
		VenueBookingSearchCriteria bookingSearchCriteria = VenueBookingSearchCriteria.builder()
				.bookingNo(bookingNo).build();
		List<VenueBookingDetail> bookingDetails = bookingRepository.getBookingDetails(bookingSearchCriteria);
		if (bookingDetails.isEmpty()) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}
		VenueBookingDetail bookingDetail = bookingDetails.get(0);
		venueBookingRequest.setVenueBookingApplication(bookingDetail);
		try {
			bookingRepository.updateBookingSynchronously(bookingDetail.getBookingId(), venueBookingRequest.getRequestInfo().getUserInfo().getUuid(), paymentDetail, status.toString());
		} catch (Exception e) {
			log.error("Error while updating booking synchronously for booking no : " + bookingNo, e);
			throw new CustomException("BOOKING_UPDATE_FAILED",
					"Failed to update booking status for : " + bookingNo);
		}
		if(deleteBookingTimer) {
			log.info("Deleting booking timer with booking id  {}", venueBookingRequest.getVenueBookingApplication().getBookingId());
			bookingTimerService.deleteBookingTimer(venueBookingRequest.getVenueBookingApplication().getBookingId(), false);
		}
	}

	private void convertBookingRequest(VenueBookingRequest venueBookingRequest,
			VenueBookingDetail bookingDetailDB) {
		VenueBookingDetail bookingDetailRequest = venueBookingRequest.getVenueBookingApplication();
		if (bookingDetailDB.getPermissionLetterFilestoreId() == null
				&& bookingDetailRequest.getPermissionLetterFilestoreId() != null) {
			bookingDetailDB.setPermissionLetterFilestoreId(bookingDetailRequest.getPermissionLetterFilestoreId());
		}
 
		if (bookingDetailDB.getPaymentReceiptFilestoreId() == null
				&& bookingDetailRequest.getPaymentReceiptFilestoreId() != null) {
			bookingDetailDB.setPaymentReceiptFilestoreId(bookingDetailRequest.getPaymentReceiptFilestoreId());
		}
		if(bookingDetailRequest.getWorkflow()!=null) {
			bookingDetailDB.setWorkflow(bookingDetailRequest.getWorkflow());
		}
		venueBookingRequest.setVenueBookingApplication(bookingDetailDB);
		
	}

	@Override
	public VenueSlotAvailabilityResponse getCommunityHallSlotAvailability(
			VenueSlotSearchCriteria criteria, RequestInfo info) {
		if (criteria.getVenueCode() == null && CollectionUtils.isEmpty(criteria.getUnitCodes())) {
			throw new CustomException("INVALID_HALL_CODE", "Invalid hall code provided for slot search");
		}
		log.info("criteria : {}", criteria);
		List<VenueSlotAvailabilityDetail> availabiltityDetails = bookingRepository
				.getCommunityHallSlotAvailability(criteria);
		log.info("Availabiltity details fetched from DB :" + availabiltityDetails);

		List<VenueSlotAvailabilityDetail> availabiltityDetailsList = convertToCommunityHallAvailabilityResponse(
				criteria, availabiltityDetails);

		Long timerValue = -1l;
		availabiltityDetailsList = checkTimerTableForAvailaibility(info, criteria, availabiltityDetailsList);
		boolean bookingAllowed = availabiltityDetailsList.stream()
				.anyMatch(detail -> BookingStatusEnum.BOOKED.toString().equals(detail.getSlotStaus()));

		if (!bookingAllowed && Boolean.TRUE.equals(criteria.getIsTimerRequired())) {
			timerValue = bookingTimerService.managePaymentTimer(criteria, info, availabiltityDetailsList);
		}

		VenueSlotAvailabilityResponse hallSlotAvailabilityResponse = VenueSlotAvailabilityResponse
				.builder().hallSlotAvailabiltityDetails(availabiltityDetailsList).timerValue(timerValue)
				.draftId(criteria.getDraftId()).build();

		log.info("Availability details response after updating status :" + hallSlotAvailabilityResponse);
		return hallSlotAvailabilityResponse;
	}



private List<VenueSlotAvailabilityDetail> checkTimerTableForAvailaibility(
            RequestInfo info, VenueSlotSearchCriteria criteria,
		List<VenueSlotAvailabilityDetail> availabilityDetails) {

	List<BookingPaymentTimerDetails> timerDetails = bookingTimerService.getBookingFromTimerTable(info, criteria);

	if (timerDetails == null || timerDetails.isEmpty()) {
		log.info("Timer details are null or empty, returning availability details as is.");
		return availabilityDetails;
	}

	Map<VenueSlotAvailabilityDetail, VenueSlotAvailabilityDetail> slotDetailsMap = availabilityDetails
			.stream().collect(Collectors.toMap(Function.identity(), Function.identity()));
	log.info("Timer Details from db : " + timerDetails);

		timerDetails.forEach(detail -> applyTimerDetailToAvailability(info, criteria, availabilityDetails, slotDetailsMap,
				detail));

	return availabilityDetails;
}

	private void applyTimerDetailToAvailability(RequestInfo info, VenueSlotSearchCriteria criteria,
			List<VenueSlotAvailabilityDetail> availabilityDetails,
			Map<VenueSlotAvailabilityDetail, VenueSlotAvailabilityDetail> slotDetailsMap,
			BookingPaymentTimerDetails detail) {
		VenueSlotAvailabilityDetail availabilityDetail = VenueSlotAvailabilityDetail.builder()
				.venueCode(detail.getVenueCode()).code(detail.getUnitCode())
				.bookingDate(CommunityHallBookingUtil.parseLocalDateToString(detail.getBookingDate(),
						CommunityHallBookingConstants.DATE_FORMAT))
				.tenantId(detail.getTenantId()).build();

		if (availabilityDetails.contains(availabilityDetail)) {
			log.info("Booking created by user id {} and booking id {} ", criteria.getBookingId(),
					info.getUserInfo().getUuid());
			VenueSlotAvailabilityDetail slotAvailabilityDetail = slotDetailsMap.get(availabilityDetail);
			log.info("Slot Availability detail ::: " + slotAvailabilityDetail.toString());
			boolean isCreatedByCurrentUser = detail.getCreatedBy().equals(info.getUserInfo().getUuid());
			boolean existingBookingIdCheck = detail.getBookingId().equals(getTimerBookingReference(criteria));

			String fromTime = criteria.getFromTime() != null ? criteria.getFromTime() : null;
			String toTime = criteria.getToTime() != null ? criteria.getToTime() :  null;
			slotAvailabilityDetail.setFromTime(fromTime);
			slotAvailabilityDetail.setToTime(toTime);
			if (isCreatedByCurrentUser && existingBookingIdCheck) {
				log.info("inside booking created by me with same booking id ");
				slotAvailabilityDetail.setSlotStaus(BookingStatusEnum.AVAILABLE.toString());
			} else {
				slotAvailabilityDetail.setSlotStaus(BookingStatusEnum.BOOKED.toString());
			}
		}
	}

	private String getTimerBookingReference(VenueSlotSearchCriteria criteria) {
		return StringUtils.isNotBlank(criteria.getBookingId()) ? criteria.getBookingId() : criteria.getDraftId();
	}



	private List<VenueSlotAvailabilityDetail> convertToCommunityHallAvailabilityResponse(
			VenueSlotSearchCriteria criteria, List<VenueSlotAvailabilityDetail> availabiltityDetails) {

		List<VenueSlotAvailabilityDetail> availabiltityDetailsList = new ArrayList<>();
		LocalDate startDate = CommunityHallBookingUtil.parseStringToLocalDate(criteria.getBookingStartDate());

		LocalDate endDate = CommunityHallBookingUtil.parseStringToLocalDate(criteria.getBookingEndDate());

		List<LocalDate> totalDates = new ArrayList<>();
		while (!startDate.isAfter(endDate)) {
			totalDates.add(startDate);
			startDate = startDate.plusDays(1);
		}
		
		if(totalDates.size() > 3) {
			throw new CustomException(CommunityHallBookingConstants.INVALID_BOOKING_DATE_RANGE,
					"Booking is not allowed for this no of days.");
		}

		Map<String, VenueSlotAvailabilityDetail> dbAvailabilityDetails = availabiltityDetails.stream()
				.collect(Collectors.toMap(detail -> buildSlotKey(detail.getTenantId(), detail.getVenueCode(),
						detail.getCode(), detail.getBookingDate()), Function.identity(), (first, second) -> first));
		for (LocalDate date : totalDates) {
			List<String> hallCodes = new ArrayList<>();
			if (StringUtils.isNotBlank(criteria.getUnitCode())) {
				hallCodes.add(criteria.getUnitCode());
			} else {
				hallCodes.addAll(criteria.getUnitCodes());
			}
			for (String data : hallCodes) {
				String bookingDate = CommunityHallBookingUtil.parseLocalDateToString(date,
					CommunityHallBookingConstants.DATE_FORMAT);
				String key = buildSlotKey(criteria.getTenantId(), criteria.getVenueCode(), data, bookingDate);
				VenueSlotAvailabilityDetail existingDetail = dbAvailabilityDetails.get(key);
				if (existingDetail != null) {
					availabiltityDetailsList.add(existingDetail);
				} else {
					availabiltityDetailsList.add(createCommunityHallSlotAvailabiltityDetail(criteria, date, data));
				}
			}
		}

		for (VenueSlotAvailabilityDetail detail : availabiltityDetailsList) {
			int index = availabiltityDetails.indexOf(detail);
			if (index >= 0) {
				VenueSlotAvailabilityDetail dbDetail = availabiltityDetails.get(index);
				detail.setSlotStaus(BookingStatusEnum.BOOKED.toString());
				detail.setFromTime(dbDetail.getFromTime());
				detail.setToTime(dbDetail.getToTime());
			}
		}
		
		return availabiltityDetailsList;
	}

	private String buildSlotKey(String tenantId, String venueCode, String code, String bookingDate) {
		return tenantId + "|" + venueCode + "|" + code + "|" + bookingDate;
	}

	private VenueSlotAvailabilityDetail createCommunityHallSlotAvailabiltityDetail(
			VenueSlotSearchCriteria criteria, LocalDate date, String hallCode) {
		return VenueSlotAvailabilityDetail.builder()
				.venueCode(criteria.getVenueCode()).code(hallCode)
				.slotStaus(BookingStatusEnum.AVAILABLE.toString()).tenantId(criteria.getTenantId())
				.bookingDate(CommunityHallBookingUtil.parseLocalDateToString(date, "dd-MM-yyyy")).build();
	}


}
