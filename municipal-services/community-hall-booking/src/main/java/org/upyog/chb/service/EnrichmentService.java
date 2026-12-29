package org.upyog.chb.service;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.enums.BookingStatusEnum;
import org.upyog.chb.repository.IdGenRepository;
import org.upyog.chb.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.user.model.UserV2;
import org.upyog.chb.user.service.UserIdentityResolutionService;
import org.upyog.chb.util.CommunityHallBookingUtil;
import org.upyog.chb.web.models.AuditDetails;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;
import org.upyog.chb.web.models.idgen.IdResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * Enriches Community Hall Booking create and update requests with generated IDs, audit details,
 * and {@code egov-user} identity/address references.
 */
@Service
@Slf4j
public class EnrichmentService {

	private final CommunityHallBookingConfiguration config;
	private final IdGenRepository idGenRepository;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;

	public EnrichmentService(CommunityHallBookingConfiguration config,
			IdGenRepository idGenRepository,
			UserIdentityResolutionService userIdentityResolutionService,
			UserAddressMapper userAddressMapper) {
		this.config = config;
		this.idGenRepository = idGenRepository;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
	}

	/**
	 * Enriches a new booking request with caller-authorized {@code userUuid} and {@code addressId}
	 * resolved via {@code egov-user}, generated booking/slot/document IDs, audit metadata, and booking number.
	 *
	 * @param bookingRequest incoming booking create request to enrich in place
	 */
	public void enrichCreateBookingRequest(VenueBookingRequest bookingRequest) {
		String bookingId = CommunityHallBookingUtil.getRandonUUID();
		log.info("Enriching booking request for booking id :" + bookingId);
		
		VenueBookingDetail bookingDetail = bookingRequest.getVenueBookingApplication();
		RequestInfo requestInfo = bookingRequest.getRequestInfo();
		AuditDetails auditDetails = CommunityHallBookingUtil.getAuditDetails(requestInfo.getUserInfo().getUuid(), true);

		// Validate caller authorization and resolve/create userUuid and addressId in egov-user
		String mobileNumber = bookingDetail.getApplicantDetail() != null
				? bookingDetail.getApplicantDetail().getApplicantMobileNo() : null;
		String applicantName = bookingDetail.getApplicantDetail() != null
				? bookingDetail.getApplicantDetail().getApplicantName() : null;
		String authorizedUuid = userIdentityResolutionService.validateCallerAuthorization(
				requestInfo, bookingDetail.getUserUuid(), mobileNumber, applicantName, bookingDetail.getTenantId());

		UserV2 userInput = userAddressMapper.toUserInput(bookingDetail.getApplicantDetail());
		AddressV2 addressInput = userAddressMapper.toAddressV2Input(bookingDetail.getAddress(), bookingDetail.getTenantId());
		String resolvedUserUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
				requestInfo,
				authorizedUuid,
				userInput,
				addressInput,
				bookingDetail.getTenantId(),
				config.isUserAutoCreate());
		bookingDetail.setUserUuid(resolvedUserUuid);

		Long existingAddressId = bookingDetail.getAddressId();
		if (existingAddressId == null && bookingDetail.getAddress() != null
				&& StringUtils.isNumeric(bookingDetail.getAddress().getUuid())) {
			existingAddressId = Long.parseLong(bookingDetail.getAddress().getUuid());
		}
		Long resolvedAddressId = userIdentityResolutionService.resolveOrCreateAddressId(
				requestInfo,
				existingAddressId,
				resolvedUserUuid,
				addressInput,
				bookingDetail.getTenantId(),
				config.isAddressAutoCreate());
		bookingDetail.setAddressId(resolvedAddressId);

		if (bookingDetail.getApplicantDetail() != null
				&& StringUtils.isNotBlank(bookingDetail.getApplicantDetail().getApplicantAlternateMobileNo())
				&& StringUtils.isBlank(bookingDetail.getAlternateMobileNo())) {
			bookingDetail.setAlternateMobileNo(bookingDetail.getApplicantDetail().getApplicantAlternateMobileNo());
		}
		
		bookingDetail.setAuditDetails(auditDetails);
		bookingDetail.setBookingId(bookingId);
		bookingDetail.setApplicationDate(auditDetails.getCreatedTime());
		bookingDetail.setBookingStatus(BookingStatusEnum.valueOf(bookingDetail.getBookingStatus()).toString());
		
		bookingDetail.getBookingSlotDetails().forEach(slot -> {
			slot.setBookingId(bookingId);
			slot.setSlotId(CommunityHallBookingUtil.getRandonUUID());
			slot.setStatus(BookingStatusEnum.valueOf(slot.getStatus()).toString());
			slot.setAuditDetails(auditDetails);
		});
		
		bookingDetail.getUploadedDocumentDetails().forEach(document -> {
			document.setBookingId(bookingId);
			document.setDocumentDetailId(CommunityHallBookingUtil.getRandonUUID());
			document.setAuditDetails(auditDetails);
		});


		if (bookingDetail.getApplicantDetail() != null) {
			bookingDetail.getApplicantDetail().setBookingId(bookingId);
			bookingDetail.getApplicantDetail().setApplicantDetailId(CommunityHallBookingUtil.getRandonUUID());
			bookingDetail.getApplicantDetail().setAuditDetails(auditDetails);
		}
	
		if (bookingDetail.getAddress() != null && resolvedAddressId != null) {
			bookingDetail.getAddress().clearServerOwnedFields();
			bookingDetail.getAddress().setId(resolvedAddressId);
			bookingDetail.getAddress().setTenantId(bookingDetail.getTenantId());
		}

		List<String> customIds = getIdList(requestInfo, bookingDetail.getTenantId(),
				config.getCommunityHallBookingIdKey(), config.getCommunityHallBookingIdFromat(), 1);
		
		log.info("Enriched booking request for booking no :" + customIds.get(0));

		bookingDetail.setBookingNo(customIds.get(0));

	}

	private List<String> getIdList(RequestInfo requestInfo, String tenantId, String idKey, String idformat, int count) {
		List<IdResponse> idResponses = idGenRepository.getId(requestInfo, tenantId, idKey, idformat, count)
				.getIdResponses();

		if (CollectionUtils.isEmpty(idResponses))
			throw new CustomException("IDGEN ERROR", "No ids returned from idgen Service");

		return idResponses.stream().map(IdResponse::getId).toList();
	}

	public void enrichUpdateBookingRequest(VenueBookingRequest communityHallsBookingRequest, BookingStatusEnum statusEnum) {
		AuditDetails auditDetails = CommunityHallBookingUtil.getAuditDetails(communityHallsBookingRequest.getRequestInfo().getUserInfo().getUuid(), false);
		VenueBookingDetail bookingDetail = communityHallsBookingRequest.getVenueBookingApplication();
		if(statusEnum != null) {
			bookingDetail.setBookingStatus(statusEnum.toString());
			bookingDetail.getBookingSlotDetails().forEach(slot -> slot.setStatus(statusEnum.toString()));
		}
		communityHallsBookingRequest.getVenueBookingApplication().setPaymentDate(auditDetails.getLastModifiedTime());
		communityHallsBookingRequest.getVenueBookingApplication().setAuditDetails(auditDetails);
		
	}

}
