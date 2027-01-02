package org.upyog.adv.service.impl;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.enums.BookingStatusEnum;
import org.upyog.adv.repository.BookingRepository;
import org.upyog.adv.service.BookingService;
import org.upyog.adv.service.DemandService;
import org.upyog.adv.service.EnrichmentService;
import org.upyog.adv.service.PaymentTimerService;
import org.upyog.adv.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.upyog.adv.user.service.UserIdentityResolutionService;
import org.upyog.adv.util.BookingUtil;
import org.upyog.adv.util.EncryptionDecryptionUtil;
import org.upyog.adv.util.MdmsUtil;
import org.upyog.adv.validator.BookingValidator;
import org.upyog.adv.web.models.AdvertisementDraftDetail;
import org.upyog.adv.web.models.AdvertisementSearchCriteria;
import org.upyog.adv.web.models.AdvertisementSlotAvailabilityDetail;
import org.upyog.adv.web.models.AdvertisementSlotAvailabilityResponse;
import org.upyog.adv.web.models.AdvertisementSlotSearchCriteria;
import org.upyog.adv.web.models.ApplicantDetail;
import org.upyog.adv.web.models.BookingDetail;
import org.upyog.adv.web.models.BookingRequest;
import org.upyog.adv.web.models.CartDetail;

import digit.models.coremodels.PaymentDetail;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of booking operations for advertisement slot reservations.
 *
 * <p>This service contains timer-aware slot availability handling, draft cleanup,
 * and booking creation logic that reconciles draft timer holds with final
 * booking identifiers.</p>
 *
 * <p>Timer logic is used to keep slot holds active during payment and to
 * reflect held or booked slots when checking availability.</p>
 */
@Service
@Slf4j
public class BookingServiceImpl implements BookingService {

	private final MdmsUtil mdmsUtil;
	private final BookingRepository bookingRepository;
	private final BookingValidator bookingValidator;
	private final EnrichmentService enrichmentService;
	private final DemandService demandService;
	private final PaymentTimerService paymentTimerService;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final BookingConfiguration bookingConfiguration;
	private final UserAddressMapper userAddressMapper;
	private final EncryptionDecryptionUtil encryptionDecryptionUtil;

	/**
	 * Constructs a {@link BookingServiceImpl} with all required dependencies.
	 */
	public BookingServiceImpl(MdmsUtil mdmsUtil, @Lazy BookingRepository bookingRepository,
			BookingValidator bookingValidator, EnrichmentService enrichmentService, DemandService demandService,
			PaymentTimerService paymentTimerService,
			UserIdentityResolutionService userIdentityResolutionService,
			BookingConfiguration bookingConfiguration,
			UserAddressMapper userAddressMapper,
			EncryptionDecryptionUtil encryptionDecryptionUtil) {
		this.mdmsUtil = mdmsUtil;
		this.bookingRepository = bookingRepository;
		this.bookingValidator = bookingValidator;
		this.enrichmentService = enrichmentService;
		this.demandService = demandService;
		this.paymentTimerService = paymentTimerService;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.bookingConfiguration = bookingConfiguration;
		this.userAddressMapper = userAddressMapper;
		this.encryptionDecryptionUtil = encryptionDecryptionUtil;
	}

	/**
	 * Creates a new advertisement booking and reconciles draft timer holds.
	 *
	 * <p>After the booking is persisted, this method updates any existing timer
	 * entries that were held against a draft id so they reference the final
	 * booking identifier instead.</p>
	 *
	 * @param bookingRequest booking request containing applicant and slot data
	 * @return created booking details with final identifiers
	 */
	@Override
	public BookingDetail createBooking(@Valid BookingRequest bookingRequest) {
		log.info("Create advertisement booking for user : " + bookingRequest.getRequestInfo().getUserInfo().getId());
		String uuid = bookingRequest.getRequestInfo().getUserInfo().getUuid();
		String tenantId = bookingRequest.getBookingApplication().getTenantId().split("\\.")[0];
		if (bookingRequest.getBookingApplication().getTenantId().split("\\.").length == 1) {
			throw new CustomException(BookingConstants.INVALID_TENANT,
					"Please provide valid tenant id for booking creation");
		}

		Object mdmsData = mdmsUtil.mDMSCall(bookingRequest.getRequestInfo(), tenantId);

		// 1. Validate request master data to confirm it has only valid data in records
		bookingValidator.validateCreate(bookingRequest, mdmsData);

		// 2. Resolve or conditionally create citizen userUuid and addressId in egov-user
		BookingDetail bookingApplication = bookingRequest.getBookingApplication();
		// Populate additionalInfo from applicantDetail before sanitizing & encrypting
		if (bookingApplication.getApplicantDetail() != null
				&& StringUtils.isNotBlank(bookingApplication.getApplicantDetail().getApplicantEmailId())) {
			if (bookingApplication.getAdditionalInfo() == null) {
				bookingApplication.setAdditionalInfo(new LinkedHashMap<>());
			}
			bookingApplication.getAdditionalInfo().putIfAbsent(
					"emailId", bookingApplication.getApplicantDetail().getApplicantEmailId());
		}
		// Allow-list and encrypt additionalInfo (e.g. emailId) before persisting
		sanitizeAdditionalInfo(bookingApplication);
		if (bookingApplication.getCartDetails() != null) {
			bookingApplication.getCartDetails().forEach(cart -> cart.setAdditionalInfo(null));
		}
		if (StringUtils.isNotBlank(bookingApplication.getDraftId())
				&& !bookingRepository.draftExists(bookingApplication.getDraftId(), uuid)) {
			throw new CustomException(BookingConstants.INVALID_DRAFT_ID, "Draft not found or already used");
		}
		if (bookingApplication.getApplicantDetail() != null
				&& StringUtils.isNotBlank(bookingApplication.getApplicantDetail().getApplicantAlternateMobileNo())) {
			ApplicantDetail toEncrypt = ApplicantDetail.builder()
					.applicantAlternateMobileNo(
							bookingApplication.getApplicantDetail().getApplicantAlternateMobileNo())
					.build();
			ApplicantDetail encrypted = encryptionDecryptionUtil.encryptObject(toEncrypt,
					BookingConstants.ADV_APPLICANT_DETAIL_ENCRYPTION_KEY, ApplicantDetail.class);
			bookingApplication.setAlternateMobileNo(
					encrypted != null ? encrypted.getApplicantAlternateMobileNo() : null);
		}
		enforceUserUuidAccess(bookingRequest.getRequestInfo(), bookingApplication);
		boolean autoCreateUser = bookingConfiguration.isAutoCreateUserDefault();
		boolean autoCreateAddress = bookingConfiguration.isAutoCreateAddressDefault();

		AddressV2 addressInput = userAddressMapper.toAddressV2Input(
				bookingApplication.getAddress(), bookingApplication.getTenantId());

		String resolvedUserUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
				bookingRequest.getRequestInfo(),
				bookingApplication.getUserUuid(),
				userAddressMapper.toUserInput(bookingApplication.getApplicantDetail()),
				addressInput,
				bookingApplication.getTenantId(),
				autoCreateUser);
		bookingApplication.setUserUuid(resolvedUserUuid);

		Long resolvedAddressId = userIdentityResolutionService.resolveOrCreateAddressId(
				bookingRequest.getRequestInfo(),
				bookingApplication.getAddressId(),
				resolvedUserUuid,
				addressInput,
				bookingApplication.getTenantId(),
				autoCreateAddress);
		bookingApplication.setAddressId(resolvedAddressId);

		// 3. Add fields that has custom logic like booking no, ids using UUID
		enrichmentService.enrichCreateBookingRequest(bookingRequest);

		demandService.createDemand(bookingRequest, mdmsData, true);

		// 4. Persist the request using persister service
		bookingRepository.saveBooking(bookingRequest);
		// Clear ciphertext after Kafka push so raw encrypted alternateMobileNo is not returned in the HTTP response
		bookingApplication.setAlternateMobileNo(null);

		String draftId = bookingRequest.getBookingApplication().getDraftId();

		String bookingId = bookingRequest.getBookingApplication().getBookingId();

		BookingDetail bookingDetails = bookingRequest.getBookingApplication();

		List<AdvertisementDraftDetail> draftData = bookingRepository.getDraftData(uuid);
		
		String draftIdFromDraft = "";

		if (draftData != null && !draftData.isEmpty()) {
		     draftIdFromDraft = draftData.get(0).getDraftId(); 
		}

		/*
		 * Slot-search stores the draft id in the timer table until the booking is
		 * created. After enrichment generates the final booking id and booking number,
		 * the timer rows are moved from draft id to the real booking reference.
		 */
		bookingRepository.updateTimerBookingId(bookingId, bookingDetails.getBookingNo(), draftIdFromDraft);

		if (StringUtils.isNotBlank(draftId)) {
			log.info("Deleting draft entry for draft id: " + draftId);
			bookingRepository.deleteDraftApplication(draftId);
		}

		return bookingDetails;
	}

	@Override
	public List<BookingDetail> getBookingDetails(AdvertisementSearchCriteria advertisementSearchCriteria,
			RequestInfo info) {
		log.info("loading data based on criteria" + advertisementSearchCriteria);

		scopeCitizenSearchCriteria(advertisementSearchCriteria, info);
		bookingValidator.validateSearch(info, advertisementSearchCriteria);

		if (!resolveUserUuidFilter(advertisementSearchCriteria, info)) {
			return Collections.emptyList();
		}

		List<BookingDetail> bookingDetails = bookingRepository.getBookingDetails(advertisementSearchCriteria);

		if (CollectionUtils.isEmpty(bookingDetails)) {
			return bookingDetails;
		}
		enrichBookingUsersAndAddresses(bookingDetails, info, false);

		return bookingDetails;
	}

	/**
	 * Searches advertisement bookings and returns a lightweight summary projection
	 * containing only core booking fields, applicant name, and cart location/date.
	 *
	 * @param advertisementSearchCriteria search criteria
	 * @param info                        request metadata
	 * @return list of summary {@link BookingDetail} records
	 */
	@Override
	public List<BookingDetail> getBookingSummary(AdvertisementSearchCriteria advertisementSearchCriteria,
			RequestInfo info) {
		log.info("loading summary data based on criteria" + advertisementSearchCriteria);

		scopeCitizenSearchCriteria(advertisementSearchCriteria, info);
		bookingValidator.validateSearch(info, advertisementSearchCriteria);

		if (!resolveUserUuidFilter(advertisementSearchCriteria, info)) {
			return Collections.emptyList();
		}

		List<BookingDetail> bookingDetails = bookingRepository.getBookingDetails(advertisementSearchCriteria);

		if (CollectionUtils.isEmpty(bookingDetails)) {
			return bookingDetails;
		}
		enrichBookingUsersAndAddresses(bookingDetails, info, true);

		return bookingDetails.stream()
				.map(this::toSummaryBookingDetail)
				.collect(Collectors.toList());
	}

	@Override
	public Integer getBookingCount(@Valid AdvertisementSearchCriteria criteria, @NonNull RequestInfo requestInfo) {
		criteria.setCountCall(true);
		if (!resolveUserUuidFilter(criteria, requestInfo)) {
			return 0;
		}
		return bookingRepository.getBookingCount(criteria);
	}

	/**
	 * Pre-resolves {@code mobileNumber} and {@code applicantName} filters via {@code egov-user}
	 * into {@code criteria.userUuids}. Returns {@code false} when filters were supplied but no
	 * matching users exist so callers can short-circuit.
	 */
	private boolean resolveUserUuidFilter(AdvertisementSearchCriteria criteria, RequestInfo info) {
		if (criteria.getMobileNumber() == null && criteria.getApplicantName() == null) {
			return true;
		}
		List<String> matchedUuids = userIdentityResolutionService.searchUserUuids(
				info,
				criteria.getTenantId(),
				criteria.getMobileNumber(),
				criteria.getApplicantName());
		if (CollectionUtils.isEmpty(matchedUuids)) {
			return false;
		}
		criteria.setUserUuids(matchedUuids);
		return true;
	}

	/**
	 * Enriches fetched bookings with citizen details (batched {@code /user/_search})
	 * and address details ({@code /address/_search} by {@code addressId}).
	 */
	private void enrichBookingUsersAndAddresses(List<BookingDetail> bookingDetails, RequestInfo info,
			boolean summaryOnly) {
		List<String> userUuids = bookingDetails.stream()
				.map(BookingDetail::getUserUuid)
				.filter(StringUtils::isNotBlank)
				.distinct()
				.collect(Collectors.toList());

		// Batch-fetch users and addresses once per page to avoid N+1 HTTP calls to egov-user
		Map<String, User> usersMap = userIdentityResolutionService.fetchUsersMap(info, userUuids);
		Map<Long, AddressV2> addressesMap = summaryOnly
				? Collections.emptyMap()
				: userIdentityResolutionService.fetchAddressesMap(info, userUuids);

		List<BookingDetail> bookingsWithAltMobile = new ArrayList<>();
		List<ApplicantDetail> toDecryptList = new ArrayList<>();

		for (BookingDetail booking : bookingDetails) {
			if (StringUtils.isNotBlank(booking.getUserUuid())) {
				User user = usersMap.get(booking.getUserUuid());
				if (user != null) {
					booking.setApplicantDetail(userAddressMapper.toApplicantDetail(booking.getBookingId(), user));
					// Decrypt additionalInfo.emailId only on detail search (!summaryOnly)
					if (!summaryOnly && booking.getAdditionalInfo() != null
							&& booking.getAdditionalInfo().get("emailId") != null
							&& StringUtils.isNotBlank(String.valueOf(booking.getAdditionalInfo().get("emailId")))) {
						ApplicantDetail toDecryptEmail = ApplicantDetail.builder()
								.applicantEmailId(String.valueOf(booking.getAdditionalInfo().get("emailId")))
								.build();
						ApplicantDetail decryptedEmail = encryptionDecryptionUtil.decryptObject(toDecryptEmail,
								BookingConstants.ADV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY,
								ApplicantDetail.class, info);
						if (decryptedEmail != null && StringUtils.isNotBlank(decryptedEmail.getApplicantEmailId())) {
							booking.getApplicantDetail().setApplicantEmailId(decryptedEmail.getApplicantEmailId());
						} else {
							log.warn("Failed to decrypt additionalInfo.emailId for bookingId: {}",
									booking.getBookingId());
						}
						booking.getAdditionalInfo().remove("emailId");
						if (booking.getAdditionalInfo().isEmpty()) {
							booking.setAdditionalInfo(null);
						}
					}
					if (!summaryOnly && StringUtils.isNotBlank(booking.getAlternateMobileNo())) {
						bookingsWithAltMobile.add(booking);
						toDecryptList.add(ApplicantDetail.builder()
								.applicantAlternateMobileNo(booking.getAlternateMobileNo())
								.build());
					}
				}
			}
			booking.setAlternateMobileNo(null);
			if (!summaryOnly && booking.getAddressId() != null) {
				AddressV2 addr = addressesMap.get(booking.getAddressId());
				if (addr == null) {
					addr = userIdentityResolutionService.fetchAddressById(info, booking.getAddressId());
				}
				if (addr != null) {
					booking.setAddress(userAddressMapper.toAdvAddress(addr));
				}
			}
		}

		if (!toDecryptList.isEmpty()) {
			try {
				List<ApplicantDetail> decryptedList = encryptionDecryptionUtil.decryptObject(toDecryptList,
						BookingConstants.ADV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, ApplicantDetail.class, info);
				for (int i = 0; i < bookingsWithAltMobile.size(); i++) {
					ApplicantDetail decrypted = decryptedList != null && i < decryptedList.size()
							? decryptedList.get(i)
							: null;
					if (decrypted != null && StringUtils.isNotBlank(decrypted.getApplicantAlternateMobileNo())) {
						bookingsWithAltMobile.get(i).getApplicantDetail()
								.setApplicantAlternateMobileNo(decrypted.getApplicantAlternateMobileNo());
					} else {
						log.warn("Failed to decrypt alternateMobileNo for bookingId: {}",
								bookingsWithAltMobile.get(i).getBookingId());
					}
				}
			} catch (Exception ex) {
				log.warn("Failed to batch-decrypt alternateMobileNo for {} bookings, keeping stored values",
						bookingsWithAltMobile.size(), ex);
			}
		}
	}

	/**
	 * Checks availability for a single advertisement slot criteria and adjusts
	 * the response based on currently active timer holds.
	 *
	 * <p>Timer-held slots may remain available for the current user but are
	 * marked booked for other users.</p>
	 *
	 * @param criteria slot search criteria
	 * @param requestInfo request metadata and authenticated user details
	 * @return availability details after applying timer status updates
	 */
	@Override
	public List<AdvertisementSlotAvailabilityDetail> checkAdvertisementSlotAvailability(
			AdvertisementSlotSearchCriteria criteria, RequestInfo requestInfo) {

		List<AdvertisementSlotAvailabilityDetail> availabilityDetails = bookingRepository
				.getAdvertisementSlotAvailability(criteria);
		log.info("Fetched availability details: " + availabilityDetails);

		List<AdvertisementSlotAvailabilityDetail> availabilityDetailsResponse = convertToAdvertisementAvailabilityResponse(
				criteria, availabilityDetails);

		updateSlotAvailaibilityStatusFromTimer(availabilityDetailsResponse, criteria, requestInfo);
		log.info("Updated availability details: " + availabilityDetailsResponse);

		return availabilityDetailsResponse;
	}
	
	/**
	 * Evaluates availability for multiple advertisement slot search criteria and
	 * applies timer holds when necessary.
	 *
	 * <p>If any of the requested slot criteria require a timer, existing draft
	 * timer holds are cleaned up and a new booking timer is inserted for the
	 * requested availability details.</p>
	 *
	 * @param criteriaList list of slot search criteria
	 * @param requestInfo request metadata and authenticated user details
	 * @return merged availability details with timer-based booking status applied
	 */
	@Override
	public AdvertisementSlotAvailabilityResponse getAdvertisementSlotAvailability(
	        List<AdvertisementSlotSearchCriteria> criteriaList, RequestInfo requestInfo) {

	    List<AdvertisementSlotAvailabilityDetail> allAvailabilityDetails = new ArrayList<>();
	        
	    for (AdvertisementSlotSearchCriteria criteria : criteriaList) {
	        List<AdvertisementSlotAvailabilityDetail> availabilityDetails = checkAdvertisementSlotAvailability(criteria, requestInfo);
	        allAvailabilityDetails.addAll(availabilityDetails);
	       
	    }

	    boolean isTimerRequiredForAnyCriteria = criteriaList.stream()
	            .anyMatch(criteria -> criteria.getIsTimerRequired());
	    
	    boolean slotBookedFlag = setSlotBookedFlag(allAvailabilityDetails);
	    log.info("Slot booked flag for criteria : " + slotBookedFlag);
	    if (isTimerRequiredForAnyCriteria) {
	        paymentTimerService.deleteDataFromTimerAndDraft(requestInfo.getUserInfo().getUuid(), criteriaList.get(0).getDraftId(), criteriaList.get(0).getBookingId());
	    }
	    
	    long timerValue = 0;
	    if (isTimerRequiredForAnyCriteria && !slotBookedFlag) {
	        // Insert the timer for all criteria at once
	        timerValue = paymentTimerService.insertBookingIdForTimer(criteriaList, requestInfo);
	        log.info("Inserted booking ID for timer for all criteria. Timer value: " + timerValue);
	    }

	    String draftId = getDraftId(allAvailabilityDetails, requestInfo);
	   
	    return AdvertisementSlotAvailabilityResponse.builder()
	            .advertisementSlotAvailabiltityDetails(allAvailabilityDetails)
	            .slotBooked(slotBookedFlag)
	            .draftId(draftId)
	            .timerValue(timerValue)
	            .build();
	}

	/**
	 * Determines whether any slot in the availability response is already booked.
	 *
	 * @param details slot availability details to inspect
	 * @return {@code true} if any slot is booked; otherwise {@code false}
	 */
	@Override
	public boolean setSlotBookedFlag(List<AdvertisementSlotAvailabilityDetail> details) {
	    // Check if any slot is booked and return true if so
	    return details.stream()
	            .anyMatch(slot -> BookingStatusEnum.BOOKED.toString().equals(slot.getSlotStaus()));
	}


	private List<AdvertisementSlotAvailabilityDetail> convertToAdvertisementAvailabilityResponse(
			AdvertisementSlotSearchCriteria criteria, List<AdvertisementSlotAvailabilityDetail> availabiltityDetails) {

		List<AdvertisementSlotAvailabilityDetail> availabiltityDetailsResponse = new ArrayList<>();
		LocalDate startDate = BookingUtil.parseStringToLocalDate(criteria.getBookingStartDate());
		LocalDate endDate = BookingUtil.parseStringToLocalDate(criteria.getBookingEndDate());

		List<LocalDate> totalDates = new ArrayList<>();

		// Calculating list of dates for booking
		while (!startDate.isAfter(endDate)) {
			totalDates.add(startDate);
			startDate = startDate.plusDays(1);
		}

		// Enforcing the maximum booking days constraint
		if (totalDates.size() > 90) {
			throw new CustomException(BookingConstants.INVALID_BOOKING_DATE_RANGE,
					"Booking is not allowed for this number of days.");
		}

		// Create a slot availability detail for each date
		totalDates.forEach(date -> availabiltityDetailsResponse
				.add(createAdvertisementSlotAvailabiltityDetail(criteria, date)));

	
		// Set advertisement status to 'BOOKED' if already booked
		availabiltityDetailsResponse.forEach(detail -> {
			if (availabiltityDetails.contains(detail)) {
				detail.setSlotStaus(BookingStatusEnum.BOOKED.toString());
				detail.setBookingId(criteria.getBookingId());
			}

		});
		
		log.info("Availability details response after updating status: " + availabiltityDetailsResponse);

		return availabiltityDetailsResponse;
	}



	/**
	 * Updates availability details based on timer-held slot entries from the database.
	 *
	 * <p>If a timer entry belongs to the current user and matches the active draft or
	 * booking id, the slot remains available. Otherwise, it is marked as booked.</p>
	 *
	 * @param availabilityDetailsResponse current availability response list
	 * @param criteria slot search criteria used to query timer entries
	 * @param requestInfo request metadata and authenticated user details
	 * @return availability details with timer status updates applied
	 */
	public List<AdvertisementSlotAvailabilityDetail> updateSlotAvailaibilityStatusFromTimer(
			List<AdvertisementSlotAvailabilityDetail> availabilityDetailsResponse,
			AdvertisementSlotSearchCriteria criteria, RequestInfo requestInfo) { 

		List<AdvertisementSlotAvailabilityDetail> bookedSlotsFromTimer = bookingRepository.getBookedSlots(criteria,
				requestInfo);
		if (bookedSlotsFromTimer == null || bookedSlotsFromTimer.isEmpty()) {
			log.info("Timer details are null or empty, returning availability details as is.");
		}

		Map<AdvertisementSlotAvailabilityDetail, AdvertisementSlotAvailabilityDetail> slotDetailsMap = availabilityDetailsResponse
				.stream().collect(Collectors.toMap(Function.identity(), Function.identity()));
		log.info("Timer Details from db : " + bookedSlotsFromTimer);

		bookedSlotsFromTimer.forEach(detail -> {
			AdvertisementSlotAvailabilityDetail availabilityDetail = AdvertisementSlotAvailabilityDetail.builder()
					.addType(detail.getAddType()).location(detail.getLocation()).faceArea(detail.getFaceArea())
					.nightLight(detail.getNightLight()).bookingDate(detail.getBookingDate()).build();

			// Check if the timerDetails set contains this booking and if it's created by
			// the current user
			// Update the slot status based on the comparison
			if (availabilityDetailsResponse.contains(availabilityDetail)) {
				
				AdvertisementSlotAvailabilityDetail slotAvailabilityDetail = slotDetailsMap.get(availabilityDetail);

				boolean isCreatedByCurrentUser = detail.getUuid().equals(requestInfo.getUserInfo().getUuid());
				boolean existingBookingId =
				detail.getBookingId().equals(criteria.getBookingId());
				
				boolean existingDraftId = false;
				 String draftId = getDraftId(availabilityDetailsResponse, requestInfo);
				 if(!StringUtils.isBlank(criteria.getDraftId())) {
					 existingDraftId = draftId.equals(criteria.getDraftId());
				 }
				if (isCreatedByCurrentUser && (existingBookingId || existingDraftId)) {
					log.info("inside booking created by me with same booking id ");
					slotAvailabilityDetail.setSlotStaus(BookingStatusEnum.AVAILABLE.toString());
				} else {
					slotAvailabilityDetail.setSlotStaus(BookingStatusEnum.BOOKED.toString());
				}
			}

		});

		return availabilityDetailsResponse;

	}
	
	/**
	 * Resolves the current draft id for the authenticated user.
	 *
	 * @param availabiltityDetailsResponse list of availability details (unused for lookup)
	 * @param requestInfo request metadata and authenticated user details
	 * @return the current draft id if present, otherwise {@code null}
	 */
	@Override
	public String getDraftId(List<AdvertisementSlotAvailabilityDetail> availabiltityDetailsResponse,
            RequestInfo requestInfo) {
		List<AdvertisementDraftDetail> draftData = bookingRepository.getDraftData(requestInfo.getUserInfo().getUuid());

		if (draftData != null && !draftData.isEmpty()) {
		    String draftId = draftData.get(0).getDraftId(); 
		    return (draftId != null && !draftId.isEmpty()) ? draftId : null;
		}
		return null;
	}


	private AdvertisementSlotAvailabilityDetail createAdvertisementSlotAvailabiltityDetail(
			AdvertisementSlotSearchCriteria criteria, LocalDate date) {
		return AdvertisementSlotAvailabilityDetail.builder()
				.addType(criteria.getAddType()).faceArea(criteria.getFaceArea()).location(criteria.getLocation())
				.nightLight(criteria.getNightLight()).slotStaus(BookingStatusEnum.AVAILABLE.toString())
				.tenantId(criteria.getTenantId()).bookingDate(BookingUtil.parseLocalDateToString(date, "yyyy-MM-dd"))
				.build();
	}

	// This method updates booking from the booking number, searches the booking num
	// and get its details, if payment detail is not null the it sets the receipt
	// number and payment date
	@Override
	public BookingDetail updateBooking(BookingRequest advertisementBookingRequest, PaymentDetail paymentDetail,
			BookingStatusEnum status) {
		String bookingNo = advertisementBookingRequest.getBookingApplication().getBookingNo();
		log.info("Updating booking for booking no : " + bookingNo);
		if (bookingNo == null) {
			return null;
		}
		AdvertisementSearchCriteria advertisementSearchCriteria = AdvertisementSearchCriteria.builder()
				.bookingNo(bookingNo).build();
		List<BookingDetail> bookingDetails = bookingRepository.getBookingDetails(advertisementSearchCriteria);
		if (bookingDetails.isEmpty()) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}

		convertBookingRequest(advertisementBookingRequest, bookingDetails.get(0));

		enrichmentService.enrichUpdateBookingRequest(advertisementBookingRequest, status);

		// Update payment date and receipt no on successful payment when payment detail
		// object is received
		if (paymentDetail != null) {
			advertisementBookingRequest.getBookingApplication().setReceiptNo(paymentDetail.getReceiptNumber());
			advertisementBookingRequest.getBookingApplication().setPaymentDate(paymentDetail.getReceiptDate());
		}
		bookingRepository.updateBooking(advertisementBookingRequest);
		log.info("fetched booking detail and updated status "
				+ advertisementBookingRequest.getBookingApplication().getBookingStatus());
		return advertisementBookingRequest.getBookingApplication();
	}

	@Transactional
	public BookingDetail updateBookingSynchronously(BookingRequest advertisementBookingRequest,
			PaymentDetail paymentDetail, BookingStatusEnum status) {
		String bookingNo = advertisementBookingRequest.getBookingApplication().getBookingNo();
		log.info("Updating booking for booking no : " + bookingNo);
		if (bookingNo == null) {
			return null;
		}
		AdvertisementSearchCriteria advertisementSearchCriteria = AdvertisementSearchCriteria.builder()
				.bookingNo(bookingNo).build();
		List<BookingDetail> bookingDetails = bookingRepository.getBookingDetails(advertisementSearchCriteria);
		if (bookingDetails.isEmpty()) {
			throw new CustomException("INVALID_BOOKING_CODE",
					"Booking no not valid. Failed to update booking status for : " + bookingNo);
		}

		convertBookingRequest(advertisementBookingRequest, bookingDetails.get(0));

		enrichmentService.enrichUpdateBookingRequest(advertisementBookingRequest, status);

		// Update payment date and receipt no on successful payment when payment detail
		// object is received
		if (paymentDetail != null) {
			advertisementBookingRequest.getBookingApplication().setReceiptNo(paymentDetail.getReceiptNumber());
			advertisementBookingRequest.getBookingApplication().setPaymentDate(paymentDetail.getReceiptDate());
		}

		bookingRepository.updateBookingSynchronously(advertisementBookingRequest);
		log.info("fetched booking detail and updated status "
				+ advertisementBookingRequest.getBookingApplication().getBookingStatus());
		return advertisementBookingRequest.getBookingApplication();
	}

	// This sets the paymennt receipt file store id and permission letter file store
	// id
	private void convertBookingRequest(BookingRequest advertisementbookingRequest, BookingDetail bookingDetailDB) {
		BookingDetail bookingDetailRequest = advertisementbookingRequest.getBookingApplication();
		if (bookingDetailDB.getPermissionLetterFilestoreId() == null
				&& bookingDetailRequest.getPermissionLetterFilestoreId() != null) {
			bookingDetailDB.setPermissionLetterFilestoreId(bookingDetailRequest.getPermissionLetterFilestoreId());
		}

		if (bookingDetailDB.getPaymentReceiptFilestoreId() == null
				&& bookingDetailRequest.getPaymentReceiptFilestoreId() != null) {
			bookingDetailDB.setPaymentReceiptFilestoreId(bookingDetailRequest.getPaymentReceiptFilestoreId());
		}
		advertisementbookingRequest.setBookingApplication(bookingDetailDB);
	}

	@Override
	public BookingDetail createAdvertisementDraftApplication(BookingRequest bookingRequest) {

		String draftId = bookingRequest.getBookingApplication().getDraftId();

		if (StringUtils.isNotBlank(draftId)) {

			// Update existing draft
			enrichmentService.enrichUpdateAdvertisementDraftApplicationRequest(bookingRequest);
			bookingRepository.updateDraftApplication(bookingRequest);
		}else {
		    enrichmentService.enrichCreateAdvertisementDraftApplicationRequest(bookingRequest);
		    
		    List<AdvertisementDraftDetail> draftData = bookingRepository
		            .getDraftData(bookingRequest.getRequestInfo().getUserInfo().getUuid());
		    
		   
		    if (draftData != null && !draftData.isEmpty()) {
		        String draftIdInDraft = draftData.get(0).getDraftId(); 
		        
		        if (draftIdInDraft == null) {
		            bookingRepository.saveDraftApplication(bookingRequest);
		        }
		    }
		

		}

		// Return the enriched booking application object
		return bookingRequest.getBookingApplication();
	}

	@Override
	public List<BookingDetail> getAdvertisementDraftApplicationDetails(@NonNull RequestInfo requestInfo,
			@Valid AdvertisementSearchCriteria criteria) {
		return bookingRepository.getAdvertisementDraftApplications(requestInfo, criteria);
	}

	/**
	 * Deletes a draft advertisement booking and removes any associated timer
	 * mirror entries from Redis.
	 *
	 * @param draftId draft id to delete
	 * @return confirmation message after draft discard
	 */
	public String deleteAdvertisementDraft(String draftId) {

		if (StringUtils.isNotBlank(draftId)) {
			log.info("Deleting draft entry for draft id: " + draftId);
			paymentTimerService.removeRedisMirrorForDraft(draftId);
			bookingRepository.deleteDraftApplication(draftId);
		}
		return BookingConstants.DRAFT_DISCARDED;
	}

	/**
	 * Projects a full {@link BookingDetail} into a summary view with only core fields.
	 */
	private BookingDetail toSummaryBookingDetail(BookingDetail bookingDetail) {
		ApplicantDetail summaryApplicant = null;
		if (bookingDetail.getApplicantDetail() != null) {
			summaryApplicant = ApplicantDetail.builder()
					.applicantName(bookingDetail.getApplicantDetail().getApplicantName())
					.build();
		}
		List<CartDetail> summaryCart = null;
		if (bookingDetail.getCartDetails() != null) {
			summaryCart = bookingDetail.getCartDetails().stream()
					.map(cartDetail -> CartDetail.builder()
							.location(cartDetail.getLocation())
							.bookingDate(cartDetail.getBookingDate())
							.build())
					.collect(Collectors.toList());
		}
		return BookingDetail.builder()
				.bookingId(bookingDetail.getBookingId())
				.tenantId(bookingDetail.getTenantId())
				.bookingNo(bookingDetail.getBookingNo())
				.userUuid(bookingDetail.getUserUuid())
				.bookingStatus(bookingDetail.getBookingStatus())
				.applicationDate(bookingDetail.getApplicationDate())
				.applicantDetail(summaryApplicant)
				.cartDetails(summaryCart)
				.build();
	}

	/**
	 * Restricts search criteria for {@code CITIZEN} callers to their own {@code userUuid}
	 * and clears {@code mobileNumber} and {@code applicantName} filters.
	 */
	private void scopeCitizenSearchCriteria(AdvertisementSearchCriteria criteria, RequestInfo info) {
		User caller = info != null ? info.getUserInfo() : null;
		if (caller != null && BookingConstants.CITIZEN.equalsIgnoreCase(caller.getType())
				&& StringUtils.isNotBlank(caller.getUuid())) {
			criteria.setUserUuids(Collections.singletonList(caller.getUuid()));
			criteria.setMobileNumber(null);
			criteria.setApplicantName(null);
		}
	}

	/**
	 * Restricts {@code bookingApplication.additionalInfo} to allow-listed keys and encrypts
	 * {@code applicantDetail.applicantEmailId} (if non-blank) into {@code additionalInfo.emailId}.
	 */
	private void sanitizeAdditionalInfo(BookingDetail bookingApplication) {
		String email = null;
		if (bookingApplication.getApplicantDetail() != null
				&& StringUtils.isNotBlank(bookingApplication.getApplicantDetail().getApplicantEmailId())) {
			email = bookingApplication.getApplicantDetail().getApplicantEmailId().trim();
		}
		if (StringUtils.isNotBlank(email)) {
			Map<String, Object> sanitized = new HashMap<>();
			ApplicantDetail toEncrypt = ApplicantDetail.builder().applicantEmailId(email).build();
			ApplicantDetail encrypted = encryptionDecryptionUtil.encryptObject(toEncrypt,
					BookingConstants.ADV_APPLICANT_DETAIL_ENCRYPTION_KEY, ApplicantDetail.class);
			sanitized.put("emailId", encrypted != null ? encrypted.getApplicantEmailId() : email);
			bookingApplication.setAdditionalInfo(sanitized);
		} else {
			bookingApplication.setAdditionalInfo(null);
		}
	}

	/**
	 * Enforces caller authorization on {@code bookingApplication.userUuid}:
	 * rejects missing {@code userInfo}, verifies {@code CITIZEN} callers exist in {@code egov-user}
	 * and only book for themselves, and restricts explicit {@code userUuid} for {@code EMPLOYEE}
	 * callers to roles configured in {@code adv.booking.onbehalf.roles}.
	 */
	private void enforceUserUuidAccess(RequestInfo requestInfo, BookingDetail bookingApplication) {
		User caller = requestInfo != null ? requestInfo.getUserInfo() : null;
		if (caller == null) {
			throw new CustomException(BookingConstants.UNAUTHORIZED_USER_UUID,
					"Caller userInfo is required");
		}
		String requestedUuid = bookingApplication.getUserUuid();
		if (BookingConstants.CITIZEN.equalsIgnoreCase(caller.getType())) {
			if (StringUtils.isNotBlank(requestedUuid) && !requestedUuid.trim().equals(caller.getUuid())) {
				throw new CustomException(BookingConstants.INVALID_USER_UUID,
						"Citizen caller cannot specify another user's userUuid");
			}
			if (StringUtils.isBlank(caller.getUuid()) || !userIdentityResolutionService
					.fetchUsersMap(requestInfo, Collections.singletonList(caller.getUuid()))
					.containsKey(caller.getUuid())) {
				throw new CustomException(BookingConstants.INVALID_USER_UUID,
						"Logged-in citizen user not found in egov-user");
			}
			bookingApplication.setUserUuid(caller.getUuid());
		} else if (StringUtils.isNotBlank(requestedUuid)) {
			List<String> allowedRoles = bookingConfiguration.getBookingOnBehalfRoles();
			boolean hasAllowedRole = BookingConstants.EMPLOYEE.equalsIgnoreCase(caller.getType())
					&& !CollectionUtils.isEmpty(caller.getRoles())
					&& !CollectionUtils.isEmpty(allowedRoles)
					&& caller.getRoles().stream()
							.anyMatch(role -> role != null && allowedRoles.stream()
									.anyMatch(allowed -> allowed.equalsIgnoreCase(role.getCode())));
			if (!hasAllowedRole) {
				throw new CustomException(BookingConstants.UNAUTHORIZED_USER_UUID,
						"Caller is not authorized to specify userUuid");
			}
		}
	}

}
