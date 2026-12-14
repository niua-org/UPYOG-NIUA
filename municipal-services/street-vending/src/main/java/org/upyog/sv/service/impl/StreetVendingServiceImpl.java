package org.upyog.sv.service.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.repository.StreetVendingRepository;
import org.upyog.sv.service.DemandService;
import org.upyog.sv.service.EnrichmentService;
import org.upyog.sv.service.MdmsCacheService;
import org.upyog.sv.service.StreetVendingEncryptionService;
import org.upyog.sv.service.StreetVendingService;
import org.upyog.sv.service.WorkflowService;
import org.upyog.sv.user.mapper.UserAddressMapper;
import org.upyog.sv.user.model.AddressV2;
import org.upyog.sv.user.service.UserIdentityResolutionService;
import org.upyog.sv.util.MdmsUtil;
import org.upyog.sv.util.StreetVendingUtil;
import org.upyog.sv.validator.StreetVendingValidator;
import org.upyog.sv.web.models.Address;
import org.upyog.sv.web.models.BankDetail;
import org.upyog.sv.web.models.PaymentScheduleStatus;
import org.upyog.sv.web.models.RenewalStatus;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;
import org.upyog.sv.web.models.VendorDetail;
import org.upyog.sv.web.models.workflow.State;

import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

/**
 * Core service implementation for street-vending application creation, summary/detail search,
 * workflow updates, drafts, and legacy {@code egov-user} backfill.
 */
@Service
@Slf4j
public class StreetVendingServiceImpl implements StreetVendingService {

	private final MdmsUtil util;
	private final EnrichmentService enrichmentService;
	private final StreetVendingRepository streetVendingRepository;
	private final DemandService demandService;
	private final WorkflowService workflowService;
	private final StreetVendingValidator validator;
	private final StreetVendingEncryptionService encryptionService;
	private final MdmsCacheService mdmsCache;
	/** Service for resolving/creating citizen identities and addresses in {@code egov-user}. */
	private final UserIdentityResolutionService userIdentityResolutionService;
	/** Mapper between {@code street-vending} and {@code egov-user} DTOs. */
	private final UserAddressMapper userAddressMapper;
	/** Service configuration holding {@code egov-user} auto-create flags. */
	private final StreetVendingConfiguration config;

	/**
	 * Constructs {@link StreetVendingServiceImpl} with all required service, repository,
	 * validation, encryption, and {@code egov-user} identity resolution dependencies.
	 *
	 * @param util                          MDMS utility
	 * @param enrichmentService             enrichment service for create/update
	 * @param streetVendingRepository       repository for street-vending persistence/search
	 * @param demandService                 billing demand service
	 * @param workflowService               workflow transition service
	 * @param validator                     request validator
	 * @param encryptionService             encryption/decryption service
	 * @param mdmsCache                     MDMS cache service
	 * @param userIdentityResolutionService service for resolving/creating citizen identities and addresses
	 * @param userAddressMapper             mapper between street-vending and {@code egov-user} DTOs
	 * @param config                        service configuration
	 */
	public StreetVendingServiceImpl(MdmsUtil util, EnrichmentService enrichmentService,
			StreetVendingRepository streetVendingRepository, DemandService demandService,
			WorkflowService workflowService, StreetVendingValidator validator,
			StreetVendingEncryptionService encryptionService, MdmsCacheService mdmsCache,
			UserIdentityResolutionService userIdentityResolutionService,
			UserAddressMapper userAddressMapper,
			StreetVendingConfiguration config) {
		this.util = util;
		this.enrichmentService = enrichmentService;
		this.streetVendingRepository = streetVendingRepository;
		this.demandService = demandService;
		this.workflowService = workflowService;
		this.validator = validator;
		this.encryptionService = encryptionService;
		this.mdmsCache = mdmsCache;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
		this.config = config;
		initAllowedOnBehalfRoles();
	}

	/** Pre-parsed uppercase role codes allowed to act on behalf of citizens. */
	private Set<String> allowedOnBehalfRoles = Collections.emptySet();

	/** Initializes {@link #allowedOnBehalfRoles} from {@code sv.onbehalf.roles} at construction. */
	private void initAllowedOnBehalfRoles() {
		if (config != null && StringUtils.isNotBlank(config.getOnBehalfRoles())) {
			allowedOnBehalfRoles = Arrays.stream(config.getOnBehalfRoles().split(","))
					.map(String::trim)
					.filter(StringUtils::isNotBlank)
					.map(String::toUpperCase)
					.collect(Collectors.toSet());
		}
	}

	/**
	 * Validates, enriches, resolves/creates {@code egov-user} identities and addresses,
	 * transitions workflow, encrypts, and persists a new street-vending application.
	 *
	 * @param vendingRequest street-vending create request payload
	 * @return created {@link StreetVendingDetail} with enriched primary vendor and addresses
	 */
	@Override
	public StreetVendingDetail createStreetVendingApplication(StreetVendingRequest vendingRequest) {
		RequestInfo requestInfo = vendingRequest.getRequestInfo();
		String tenantId = extractTenantId(vendingRequest);
		if (vendingRequest.getStreetVendingDetail().getTenantId().split("\\.").length == 1) {
			throw new CustomException(StreetVendingConstants.INVALID_TENANT,
					"Application cannot be created at StateLevel");
		}

		Object mdmsData = util.mDMSCall(requestInfo, tenantId);
		log.info("MDMS master data : " + mdmsData);
		// 1
		validator.validateCreate(vendingRequest, mdmsData);
		// 2
		enrichmentService.enrichCreateStreetVendingRequest(vendingRequest);
		resolveAndPersistVendorIdentities(vendingRequest);
		// 3
		State state = workflowService.updateWorkflowStatus(vendingRequest);
		vendingRequest.getStreetVendingDetail().setApplicationStatus(state.getApplicationStatus());
		// 4
		StreetVendingDetail originalDetail = copyFieldsToBeEncrypted(vendingRequest.getStreetVendingDetail());
		encryptionService.encryptObject(vendingRequest);

		// In case old application number is present, set the renewal status to RENEW_APPLICATION_CREATED
		String oldAppNo = vendingRequest.getStreetVendingDetail().getOldApplicationNo();
		if (oldAppNo != null && !oldAppNo.trim().isEmpty()) {
			log.info("Processing renewal for application: {}, old application: {}",
					vendingRequest.getStreetVendingDetail().getApplicationNo(),
					vendingRequest.getStreetVendingDetail().getOldApplicationNo());
			StreetVendingDetail detail = vendingRequest.getStreetVendingDetail();
			detail.setRenewalStatus(RenewalStatus.RENEW_APPLICATION_CREATED);
		}
		// 5
		streetVendingRepository.save(vendingRequest); // Save new application

		String draftId = vendingRequest.getStreetVendingDetail().getDraftId();
		// 6
		if (StringUtils.isNotBlank(draftId)) {
			log.info("Deleting draft entry for draft id: " + draftId);
			streetVendingRepository.deleteDraftApplication(draftId);
		}
		// 7
		StreetVendingDetail streetVendingDetail = vendingRequest.getStreetVendingDetail();
		streetVendingDetail.setVendorDetail(originalDetail.getVendorDetail());
		streetVendingDetail.setBankDetail(originalDetail.getBankDetail());
		enrichApplicationsFromUserService(Collections.singletonList(streetVendingDetail), vendingRequest.getRequestInfo());
		return streetVendingDetail;
	}

		/**
		 * Fetches full street-vending application details, decrypts sensitive fields,
		 * and batch-enriches primary vendor identity, personal addresses, locality, and vending zone.
		 *
		 * @param requestInfo                 standard UPYOG request metadata
		 * @param streetVendingSearchCriteria search criteria
		 * @return list of enriched {@link StreetVendingDetail} records
		 */
		@Override
		public List<StreetVendingDetail> getStreetVendingDetails(RequestInfo requestInfo,
				StreetVendingSearchCriteria streetVendingSearchCriteria) {
			streetVendingSearchCriteria = addCreatedByMeToCriteria(streetVendingSearchCriteria, requestInfo);
	
			if (StringUtils.isNotBlank(streetVendingSearchCriteria.getMobileNumber())) {
				String encryptedMobileNumber = encryptMobileNumber(streetVendingSearchCriteria.getMobileNumber(),
						requestInfo);
				streetVendingSearchCriteria.setMobileNumber(encryptedMobileNumber);
	
				log.info("Updated search criteria with encrypted mobile number: {}", streetVendingSearchCriteria);
			}
			
			List<StreetVendingDetail> applications = streetVendingRepository
					.getStreetVendingApplications(streetVendingSearchCriteria);
			
			if (CollectionUtils.isEmpty(applications)) {
				return new ArrayList<>();
			}
			applications = encryptionService.decryptObject(applications, requestInfo);
			enrichApplicationsFromUserService(applications, requestInfo);
			
			 for (StreetVendingDetail detail : applications) {
			        String tenantId = detail.getLocality();

			        // Set locality name
			        String localityCode = detail.getLocality();
			        if (StringUtils.isNotBlank(tenantId) && StringUtils.isNotBlank(localityCode)) {
			            String localityName = mdmsCache.getLocalityName(tenantId, localityCode, requestInfo);
			            detail.setLocalityValue(localityName);
			        }

			        // Set vending zone name
			        String vendingZoneCode = detail.getVendingZone();
			        if (StringUtils.isNotBlank(tenantId) && StringUtils.isNotBlank(vendingZoneCode)) {
			            String vendingZoneName = mdmsCache.getVendingZoneName(tenantId, vendingZoneCode, requestInfo);
			            detail.setVendingZoneValue(vendingZoneName);
			        }
			    }

			return applications;
		}

	/**
	 * Fetches a lightweight summary list of street-vending applications for list views
	 * containing {@code applicationId}, {@code applicationNo}, vendor name,
	 * {@code vendingActivity}, {@code vendingZone}, {@code applicationStatus}, and
	 * {@code validityDate}.
	 *
	 * @param requestInfo                 standard UPYOG request metadata
	 * @param streetVendingSearchCriteria search criteria
	 * @return list of summary {@link StreetVendingDetail} records
	 */
	@Override
	public List<StreetVendingDetail> getStreetVendingSummaryDetails(RequestInfo requestInfo,
			StreetVendingSearchCriteria streetVendingSearchCriteria) {
		streetVendingSearchCriteria = addCreatedByMeToCriteria(streetVendingSearchCriteria, requestInfo);
		if (StringUtils.isNotBlank(streetVendingSearchCriteria.getMobileNumber())) {
			streetVendingSearchCriteria.setMobileNumber(
					encryptMobileNumber(streetVendingSearchCriteria.getMobileNumber(), requestInfo));
		}
		List<StreetVendingDetail> applications = streetVendingRepository
				.getStreetVendingApplications(streetVendingSearchCriteria);
		if (CollectionUtils.isEmpty(applications)) {
			return new ArrayList<>();
		}
		String tenantId = applications.get(0).getTenantId();
		Set<String> vendorUuids = applications.stream()
				.map(StreetVendingDetail::getVendorUuid)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toSet());
		Map<String, Map<String, Object>> usersByUuid = vendorUuids.isEmpty()
				? Collections.emptyMap()
				: userIdentityResolutionService.fetchRawUsersByUuids(requestInfo, vendorUuids, tenantId);

		List<StreetVendingDetail> summaries = new ArrayList<>(applications.size());
		for (StreetVendingDetail app : applications) {
			String vendorName = null;
			if (StringUtils.isNotBlank(app.getVendorUuid())) {
				Map<String, Object> userMap = usersByUuid.get(app.getVendorUuid());
				if (userMap != null && userMap.get("name") != null) {
					vendorName = userMap.get("name").toString();
				}
			}
			if (vendorName == null && !CollectionUtils.isEmpty(app.getVendorDetail())) {
				encryptionService.decryptObject(app, requestInfo);
				vendorName = app.getVendorDetail().stream()
						.filter(v -> StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR
								.equalsIgnoreCase(v.getRelationshipType()))
						.map(VendorDetail::getName)
						.filter(StringUtils::isNotBlank)
						.findFirst()
						.orElse(null);
			}
			String vendingZoneValue = app.getVendingZoneValue();
			if (StringUtils.isNotBlank(app.getLocality()) && StringUtils.isNotBlank(app.getVendingZone())) {
				vendingZoneValue = mdmsCache.getVendingZoneName(app.getLocality(), app.getVendingZone(), requestInfo);
			}
			List<VendorDetail> summaryVendors = vendorName != null
					? Collections.singletonList(VendorDetail.builder()
							.relationshipType(StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR)
							.name(vendorName)
							.build())
					: Collections.emptyList();

			summaries.add(StreetVendingDetail.builder()
					.applicationId(app.getApplicationId())
					.tenantId(app.getTenantId())
					.applicationNo(app.getApplicationNo())
					.vendingActivity(app.getVendingActivity())
					.vendingZone(app.getVendingZone())
					.vendingZoneValue(vendingZoneValue)
					.applicationStatus(app.getApplicationStatus())
					.validityDate(app.getValidityDate())
					.vendorDetail(summaryVendors)
					.build());
		}
		return summaries;
	}

	/**
	 * Updates an existing street-vending application (workflow transition or renewal),
	 * enforcing citizen ownership, preserving {@code vendorUuid} and address IDs, and
	 * creating billing demand on approval.
	 *
	 * @param vendingRequest street-vending update request payload
	 * @return updated {@link StreetVendingDetail}
	 */
	@Override
	public StreetVendingDetail updateStreetVendingApplication(StreetVendingRequest vendingRequest) {
		// Validate application existence
		StreetVendingDetail existingApplication = validator.validateApplicationExistence(vendingRequest.getStreetVendingDetail());
		if (existingApplication == null) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION, "Application not found");
		}
		
		// Process based on renewal status
		StreetVendingDetail detail = vendingRequest.getStreetVendingDetail();
		// Enforce citizen ownership and prevent reassigning vendorUuid or address IDs via _update
		if (isCitizenCaller(vendingRequest.getRequestInfo())) {
			String callerUuid = vendingRequest.getRequestInfo().getUserInfo() != null
					? vendingRequest.getRequestInfo().getUserInfo().getUuid()
					: null;
			String ownerUuid = existingApplication.getVendorUuid();
			String createdBy = existingApplication.getAuditDetails() != null
					? existingApplication.getAuditDetails().getCreatedBy()
					: null;
			if (StringUtils.isBlank(callerUuid)
					|| (!callerUuid.equals(ownerUuid) && !callerUuid.equals(createdBy))) {
				throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE,
						"Caller is not authorized to update this application");
			}
		}
		detail.setVendorUuid(existingApplication.getVendorUuid());
		detail.setPermanentAddressId(existingApplication.getPermanentAddressId());
		detail.setCorrespondenceAddressId(existingApplication.getCorrespondenceAddressId());
		if (!CollectionUtils.isEmpty(detail.getVendorDetail())) {
			for (VendorDetail vendor : detail.getVendorDetail()) {
				vendor.setVendorId(existingApplication.getVendorUuid());
			}
		}
		RenewalStatus renewalStatus = detail.getRenewalStatus();
		log.info("Processing application update with renewal status: {}", renewalStatus);

		// Handle renewal in progress
		if (RenewalStatus.RENEW_IN_PROGRESS.equals(renewalStatus)) {
			handleRenewalInProgress(vendingRequest); // Create demand and update validity date when user make direct payment for renewal
		} else {
			// Process normal workflow
			processWorkflowForUpdate(vendingRequest);
		}

		// Create demand if action is APPROVE (enrich primary vendor from egov-user first)
		if (StreetVendingConstants.ACTION_APPROVE.equals(detail.getWorkflow().getAction())) {
			enrichApplicationsFromUserService(Collections.singletonList(detail), vendingRequest.getRequestInfo());
			demandService.createDemand(vendingRequest);
		}
		
		// Handle encryption and update
		StreetVendingDetail originalDetail = copyFieldsToBeEncrypted(vendingRequest.getStreetVendingDetail());
		encryptionService.encryptObject(vendingRequest);
		
		//Handle vendorPaymentFrequency update
		boolean isSchedulePaymentPending = streetVendingRepository.isSchedulePaymentPending(
			    detail.getApplicationNo(), PaymentScheduleStatus.PENDING_PAYMENT);
		
		if (!isSchedulePaymentPending) {
			detail.setVendorPaymentFrequency(detail.getVendorPaymentFrequency());
		}
		
		streetVendingRepository.update(vendingRequest);
		
		// Restore original unencrypted fields for response
		StreetVendingDetail streetVendingDetail = vendingRequest.getStreetVendingDetail();
		streetVendingDetail.setVendorDetail(originalDetail.getVendorDetail());
		streetVendingDetail.setBankDetail(originalDetail.getBankDetail());
		
		return streetVendingDetail;
	}

	/**
	 * Handle renewal in progress by creating demand and updating validity date
	 * 
	 * @param vendingRequest The street vending request
	 */
	private void handleRenewalInProgress(StreetVendingRequest vendingRequest) {
		StreetVendingDetail detail = vendingRequest.getStreetVendingDetail();
		
		// Create demand for renewal
		demandService.createDemand(vendingRequest);
		
		// Update validity date and audit details
		detail.setValidityDateForPersisterDate(
			detail.getValidityDate() != null ? detail.getValidityDate().toString() : null
		);
		detail.getAuditDetails().setLastModifiedBy(vendingRequest.getRequestInfo().getUserInfo().getUuid());
		detail.getAuditDetails().setLastModifiedTime(StreetVendingUtil.getCurrentTimestamp());
	}

	/**
	 * Process normal workflow by updating workflow status and enriching application
	 * 
	 * @param vendingRequest The street vending request
	 */
	private void processWorkflowForUpdate(StreetVendingRequest vendingRequest) {
		// Update workflow status
		State state = workflowService.updateWorkflowStatus(vendingRequest);
		
		// Enrich application with updated status
		enrichmentService.enrichStreetVendingApplicationUponUpdate(
			state.getApplicationStatus(), 
			vendingRequest
		);
	}

	private String extractTenantId(StreetVendingRequest request) {
		return request.getStreetVendingDetail().getTenantId().split("\\.")[0];
	}

	@Override
	public Integer getApplicationsCount(StreetVendingSearchCriteria streetVendingSearchCriteria,
			RequestInfo requestInfo) {
		streetVendingSearchCriteria.setCountCall(true);
		Integer bookingCount = 0;

		streetVendingSearchCriteria = addCreatedByMeToCriteria(streetVendingSearchCriteria, requestInfo);
		bookingCount = streetVendingRepository.getApplicationsCount(streetVendingSearchCriteria);

		return bookingCount;
	}

	private StreetVendingSearchCriteria addCreatedByMeToCriteria(StreetVendingSearchCriteria criteria,
			RequestInfo requestInfo) {
		if (requestInfo == null || requestInfo.getUserInfo() == null) {
			log.info("Request info is null returning criteira");
			return criteria;
		}
		List<String> roles = new ArrayList<>();
		if (!CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())) {
			for (Role role : requestInfo.getUserInfo().getRoles()) {
				if (role != null && StringUtils.isNotBlank(role.getCode())) {
					roles.add(role.getCode());
				}
			}
		}
		log.info("user roles for searching : " + roles);
		/**
		 * Citizen can see booking details only booked by him
		 */
		// Scope citizens by vendor_uuid so they see applications created directly or on their behalf
		if (roles.contains(StreetVendingConstants.CITIZEN)) {
			String callerUuid = requestInfo.getUserInfo().getUuid();
			if (StringUtils.isBlank(callerUuid)) {
				throw new CustomException(StreetVendingConstants.USER_INFO_MISSING,
						"Citizen caller UUID is required for search");
			}
			List<String> uuids = new ArrayList<>();
			uuids.add(callerUuid);
			criteria.setCreatedBy(uuids);
			log.debug("loading data of created and by me" + uuids.toString());
		}
		return criteria;
	}

	@Override
	public StreetVendingDetail createStreetVendingDraftApplication(StreetVendingRequest vendingRequest) {

		if (StringUtils.isNotBlank(vendingRequest.getStreetVendingDetail().getDraftId())) {
			enrichmentService.enrichUpdateStreetVendingDraftApplicationRequest(vendingRequest);
			streetVendingRepository.updateDraftApplication(vendingRequest);
		} else {
			enrichmentService.enrichCreateStreetVendingDraftApplicationRequest(vendingRequest);
			streetVendingRepository.saveDraftApplication(vendingRequest);
		}

		return vendingRequest.getStreetVendingDetail();
	}

	@Override
	public List<StreetVendingDetail> getStreetVendingDraftApplicationDetails(@NonNull RequestInfo requestInfo,
			@Valid StreetVendingSearchCriteria streetVendingSearchCriteria) {
		return streetVendingRepository.getStreetVendingDraftApplications(requestInfo, streetVendingSearchCriteria);
	}

	public String deleteStreetVendingDraft(String draftId) {

		if (StringUtils.isNotBlank(draftId)) {
			log.info("Deleting draft entry for draft id: " + draftId);
			streetVendingRepository.deleteDraftApplication(draftId);
		}

		return StreetVendingConstants.DRAFT_DISCARDED;
	}

	public String encryptMobileNumber(String mobileNumber, RequestInfo requestInfo) {
		if (StringUtils.isBlank(mobileNumber)) {
			throw new IllegalArgumentException("Mobile number cannot be null or blank.");
		}

		try {
			// Create a StreetVendingRequest object with the mobile number
			StreetVendingRequest streetVendingRequest = StreetVendingRequest.builder()
					.streetVendingDetail(StreetVendingDetail.builder()
							.vendorDetail(
									Collections.singletonList(VendorDetail.builder().mobileNo(mobileNumber).build()))
							.build())
					.requestInfo(requestInfo).build();

			// Encrypt the mobile number
			StreetVendingDetail encryptedDetail = encryptionService.encryptObject(streetVendingRequest);

			if (encryptedDetail == null || encryptedDetail.getVendorDetail() == null
					|| encryptedDetail.getVendorDetail().isEmpty()) {
				throw new CustomException("ENCRYPTION_FAILED", "Failed to encrypt mobile number.");
			}

			return encryptedDetail.getVendorDetail().get(0).getMobileNo();
		} catch (Exception e) {
			log.error("Error encrypting mobile number", e);
			throw new CustomException("ENCRYPTION_ERROR", "Error occurred while encrypting mobile number.");
		}
	}

	private StreetVendingDetail copyFieldsToBeEncrypted(StreetVendingDetail detail) {
		return StreetVendingDetail.builder()
				.vendorDetail(detail.getVendorDetail() != null
						? detail.getVendorDetail().stream().map(VendorDetail::new).collect(Collectors.toList())
						: null)
				.bankDetail(detail.getBankDetail() != null ? new BankDetail(detail.getBankDetail()) : null).build();
	}

	/**
	 * Resolves or creates the primary vendor's {@code vendorUuid} and personal addresses
	 * ({@code PERMANENT} and {@code CORRESPONDENCE}) in {@code egov-user}, storing them
	 * on {@link StreetVendingDetail}. If a {@code VENDOR} entry is present in
	 * {@code vendorDetail}, it is used to resolve/create the user and removed from
	 * {@code vendorDetail} so only dependent/other users are persisted in {@code eg_sv_vendor_detail}.
	 *
	 * @param vendingRequest incoming street-vending create/update request
	 */
	private void resolveAndPersistVendorIdentities(StreetVendingRequest vendingRequest) {
		StreetVendingDetail detail = vendingRequest.getStreetVendingDetail();
		if (detail == null) {
			return;
		}
		RequestInfo requestInfo = vendingRequest.getRequestInfo();
		String tenantId = detail.getTenantId();

		VendorDetail primaryVendor = null;
		if (!CollectionUtils.isEmpty(detail.getVendorDetail())) {
			for (VendorDetail vendor : detail.getVendorDetail()) {
				if (StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR.equalsIgnoreCase(vendor.getRelationshipType())) {
					primaryVendor = vendor;
					break;
				}
			}
		}

		String vendorUuid;
		if (requestInfo == null || requestInfo.getUserInfo() == null) {
			throw new CustomException(StreetVendingConstants.USER_INFO_MISSING,
					"User info is required in RequestInfo");
		}
		boolean isCitizen = isCitizenCaller(requestInfo);
		if (!isCitizen && !hasOnBehalfRole(requestInfo)) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE,
					"Caller does not have an authorized role to act on behalf of a citizen");
		}
		String callerUuid = requestInfo.getUserInfo().getUuid();

		if (isCitizen) {
			if (StringUtils.isBlank(callerUuid)) {
				throw new CustomException(StreetVendingConstants.USER_INFO_MISSING,
						"Citizen caller UUID is required");
			}
			if (StringUtils.isNotBlank(detail.getVendorUuid()) && !callerUuid.equals(detail.getVendorUuid())) {
				throw new CustomException(StreetVendingConstants.USER_UUID_REQUIRED,
						"Citizen caller cannot submit an application for a different vendorUuid");
			}
			vendorUuid = callerUuid;
			detail.setVendorUuid(vendorUuid);
			if (primaryVendor != null) {
				detail.getVendorDetail().remove(primaryVendor);
			}
		} else if (primaryVendor != null) {
			String existingUuid = StringUtils.isNotBlank(detail.getVendorUuid())
					? detail.getVendorUuid()
					: primaryVendor.getUserUuid();
			vendorUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
					requestInfo,
					existingUuid,
					userAddressMapper.toUserInput(primaryVendor),
					tenantId,
					config.isAutoCreateUserDefault());
			detail.setVendorUuid(vendorUuid);
			detail.getVendorDetail().remove(primaryVendor);
		} else {
			vendorUuid = detail.getVendorUuid();
			if (StringUtils.isBlank(vendorUuid)) {
				throw new CustomException(StreetVendingConstants.USER_UUID_REQUIRED,
						"vendorUuid is required when no VENDOR entry is provided in vendorDetail");
			}
		}

		if (!CollectionUtils.isEmpty(detail.getVendorDetail())) {
			for (VendorDetail dependent : detail.getVendorDetail()) {
				dependent.setVendorId(vendorUuid);
			}
		}

		validateAddressOwnership(requestInfo, detail, vendorUuid, tenantId);

		List<Address> addresses = detail.getAddressDetails();
		if (CollectionUtils.isEmpty(addresses)
				&& (detail.getPermanentAddressId() == null || detail.getCorrespondenceAddressId() == null)) {
			throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
					"Either addressDetails or both permanentAddressId and correspondenceAddressId must be provided");
		}
		if (!CollectionUtils.isEmpty(addresses) && !config.isAutoCreateAddressDefault()
				&& (detail.getPermanentAddressId() == null || detail.getCorrespondenceAddressId() == null)) {
			throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
					"Address auto-creation is disabled; provide permanentAddressId and correspondenceAddressId");
		}
		if (config.isAutoCreateAddressDefault() && !CollectionUtils.isEmpty(addresses)) {
			for (Address addr : addresses) {
				if (addr == null) {
					continue;
				}
				String type = addr.getAddressType();
				if (StreetVendingConstants.ADDRESS_TYPE_PERMANENT.equalsIgnoreCase(type)) {
					if (detail.getPermanentAddressId() != null) {
						throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
								"Duplicate PERMANENT address provided");
					}
					Long addrId = userIdentityResolutionService.createAddress(
							requestInfo, vendorUuid,
							userAddressMapper.toAddressV2Input(addr, StreetVendingConstants.ADDRESS_TYPE_PERMANENT, tenantId));
					detail.setPermanentAddressId(addrId);
				} else if (StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE.equalsIgnoreCase(type)) {
					if (detail.getCorrespondenceAddressId() != null) {
						throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
								"Duplicate CORRESPONDENCE address provided");
					}
					Long addrId = userIdentityResolutionService.createAddress(
							requestInfo, vendorUuid,
							userAddressMapper.toAddressV2Input(addr, StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE, tenantId));
					detail.setCorrespondenceAddressId(addrId);
				} else {
					throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
							"Unsupported addressType: " + type);
				}
			}
		}
	}

	/**
	 * Batch-enriches primary vendor details and addresses from {@code egov-user}
	 * using {@code vendorUuid}, {@code permanentAddressId}, and {@code correspondenceAddressId}
	 * on {@link StreetVendingDetail}.
	 *
	 * @param applications list of street-vending applications to enrich
	 * @param requestInfo  standard UPYOG request metadata
	 */
	private void enrichApplicationsFromUserService(List<StreetVendingDetail> applications, RequestInfo requestInfo) {
		if (CollectionUtils.isEmpty(applications)) {
			return;
		}
		String tenantId = applications.get(0).getTenantId();
		Set<String> vendorUuids = applications.stream()
				.map(StreetVendingDetail::getVendorUuid)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toSet());

		Set<Long> addressIds = applications.stream()
				.flatMap(app -> java.util.stream.Stream.of(app.getPermanentAddressId(), app.getCorrespondenceAddressId()))
				.filter(Objects::nonNull)
				.collect(Collectors.toSet());

		Map<String, Map<String, Object>> usersByUuid = vendorUuids.isEmpty()
				? Collections.emptyMap()
				: userIdentityResolutionService.fetchRawUsersByUuids(requestInfo, vendorUuids, tenantId);
		Map<Long, AddressV2> addressesById = addressIds.isEmpty()
				? Collections.emptyMap()
				: userIdentityResolutionService.fetchAddressesByIds(requestInfo, addressIds, tenantId);

		for (StreetVendingDetail app : applications) {
			if (StringUtils.isNotBlank(app.getVendorUuid())) {
				Map<String, Object> userMap = usersByUuid.get(app.getVendorUuid());
				if (userMap != null) {
					if (app.getVendorDetail() == null) {
						app.setVendorDetail(new ArrayList<>());
					}
					boolean hasVendor = app.getVendorDetail().stream()
							.anyMatch(v -> StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR
									.equalsIgnoreCase(v.getRelationshipType()));
					if (!hasVendor) {
						VendorDetail primaryVendor = VendorDetail.builder()
								.applicationId(app.getApplicationId())
								.relationshipType(StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR)
								.userUuid(app.getVendorUuid())
								.build();
						userAddressMapper.enrichVendorFromUserMap(primaryVendor, userMap);
						applyAdditionalInfoFallback(primaryVendor, app.getAdditionalInfo());
						app.getVendorDetail().add(0, primaryVendor);
					}
				}
			}

			List<Address> enrichedAddresses = new ArrayList<>();
			if (app.getPermanentAddressId() != null) {
				Address perm = userAddressMapper.toSvAddress(
						addressesById.get(app.getPermanentAddressId()), app.getVendorUuid());
				if (perm != null) {
					enrichedAddresses.add(perm);
				}
			}
			if (app.getCorrespondenceAddressId() != null) {
				Address corr = userAddressMapper.toSvAddress(
						addressesById.get(app.getCorrespondenceAddressId()), app.getVendorUuid());
				if (corr != null) {
					enrichedAddresses.add(corr);
				}
			}
			if (!enrichedAddresses.isEmpty()) {
				app.setAddressDetails(enrichedAddresses);
			}
		}
	}

	/**
	 * Checks whether the caller holds the {@code CITIZEN} role.
	 *
	 * @param requestInfo request metadata containing caller roles
	 * @return {@code true} if the caller has the {@code CITIZEN} role
	 */
	private boolean isCitizenCaller(RequestInfo requestInfo) {
		if (requestInfo == null || requestInfo.getUserInfo() == null
				|| CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())) {
			return false;
		}
		return requestInfo.getUserInfo().getRoles().stream()
				.anyMatch(r -> StreetVendingConstants.CITIZEN.equalsIgnoreCase(r.getCode()));
	}

	/**
	 * Checks whether the caller holds at least one configured employee role
	 * authorized to create or act on behalf of citizens.
	 *
	 * @param requestInfo request metadata containing caller roles
	 * @return {@code true} if the caller has an authorized on-behalf role
	 */
	private boolean hasOnBehalfRole(RequestInfo requestInfo) {
		if (requestInfo == null || requestInfo.getUserInfo() == null
				|| CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())
				|| allowedOnBehalfRoles.isEmpty()) {
			return false;
		}
		return requestInfo.getUserInfo().getRoles().stream()
				.filter(r -> StringUtils.isNotBlank(r.getCode()))
				.anyMatch(r -> allowedOnBehalfRoles.contains(r.getCode().trim().toUpperCase()));
	}

	/** {@inheritDoc} */
	@Override
	public Map<String, Integer> backfillLegacyApplications(RequestInfo requestInfo, String tenantId, int limit) {
		if (!config.isBackfillEnabled()) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE, "Backfill endpoint is disabled");
		}
		if (isCitizenCaller(requestInfo)) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE,
					"Caller is not authorized to run backfill");
		}
		int maxLimit = config.getBackfillMaxLimit();
		if (maxLimit <= 0) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION,
					"sv.backfill.max.limit must be greater than 0");
		}
		if (limit > maxLimit) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION,
					"limit exceeds configured sv.backfill.max.limit (" + maxLimit + ")");
		}
		int effectiveLimit = limit > 0 ? limit : maxLimit;
		List<StreetVendingDetail> candidates = streetVendingRepository.findApplicationsNeedingBackfill(
				tenantId, effectiveLimit);
		int updated = 0;
		int failed = 0;

		for (StreetVendingDetail candidate : candidates) {
			try {
				List<StreetVendingDetail> fullApps = streetVendingRepository.getStreetVendingApplications(
						StreetVendingSearchCriteria.builder()
								.tenantId(candidate.getTenantId())
								.applicationNumber(candidate.getApplicationNo())
								.build());
				if (CollectionUtils.isEmpty(fullApps)) {
					continue;
				}
				StreetVendingDetail app = fullApps.get(0);
				encryptionService.decryptObject(app, requestInfo);

				VendorDetail primaryVendor = CollectionUtils.isEmpty(app.getVendorDetail()) ? null
						: app.getVendorDetail().stream()
								.filter(v -> StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR
										.equalsIgnoreCase(v.getRelationshipType()))
								.findFirst()
								.orElse(null);

				String vendorUuid = candidate.getVendorUuid();
				if (StringUtils.isBlank(vendorUuid) && primaryVendor != null) {
					vendorUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
							requestInfo,
							primaryVendor.getUserUuid(),
							userAddressMapper.toUserInput(primaryVendor),
							app.getTenantId(),
							config.isAutoCreateUserDefault());
				}
				if (StringUtils.isBlank(vendorUuid)) {
					failed++;
					continue;
				}

				Long permId = candidate.getPermanentAddressId();
				Long corrId = candidate.getCorrespondenceAddressId();
				if ((permId == null || corrId == null) && primaryVendor != null) {
					List<Address> archived = streetVendingRepository.findArchiveAddressesByVendorId(primaryVendor.getId());
					for (Address addr : archived) {
						if (permId == null && StreetVendingConstants.ADDRESS_TYPE_PERMANENT
								.equalsIgnoreCase(addr.getAddressType())) {
							permId = userIdentityResolutionService.createAddress(requestInfo, vendorUuid,
									userAddressMapper.toAddressV2Input(addr,
											StreetVendingConstants.ADDRESS_TYPE_PERMANENT, app.getTenantId()));
						} else if (corrId == null && StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE
								.equalsIgnoreCase(addr.getAddressType())) {
							corrId = userIdentityResolutionService.createAddress(requestInfo, vendorUuid,
									userAddressMapper.toAddressV2Input(addr,
											StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE, app.getTenantId()));
						}
					}
				}

				streetVendingRepository.updateBackfilledIds(app.getApplicationId(), vendorUuid, permId, corrId);
				updated++;
			} catch (Exception ex) {
				log.error("Failed to backfill application {}: {}", candidate.getApplicationNo(), ex.getMessage());
				failed++;
			}
		}

		Map<String, Integer> summary = new java.util.HashMap<>();
		summary.put("processed", candidates.size());
		summary.put("updated", updated);
		summary.put("failed", failed);
		return summary;
	}

	/**
	 * Saves primary vendor personal/SV-specific attributes into {@code detail.additionalInfo.primaryVendor}
	 * as a fallback when {@code egov-user} profile fields are not updated.
	 *
	 * @param detail        target street-vending application
	 * @param primaryVendor primary vendor details from the create request
	 */
	@SuppressWarnings("unchecked")
	private void storePrimaryVendorInAdditionalInfo(StreetVendingDetail detail, VendorDetail primaryVendor) {
		if (detail == null || primaryVendor == null) {
			return;
		}
		Map<String, Object> additional = (detail.getAdditionalInfo() instanceof Map)
				? new java.util.LinkedHashMap<>((Map<String, Object>) detail.getAdditionalInfo())
				: new java.util.LinkedHashMap<>();
		Map<String, Object> pv = new java.util.LinkedHashMap<>();
		if (StringUtils.isNotBlank(primaryVendor.getName())) pv.put("name", primaryVendor.getName());
		if (StringUtils.isNotBlank(primaryVendor.getFatherName())) pv.put("fatherName", primaryVendor.getFatherName());
		if (StringUtils.isNotBlank(primaryVendor.getDob())) pv.put("dob", primaryVendor.getDob());
		if (primaryVendor.getGender() != null) pv.put("gender", primaryVendor.getGender().toString());
		if (StringUtils.isNotBlank(primaryVendor.getEmailId())) pv.put("emailId", primaryVendor.getEmailId());
		if (StringUtils.isNotBlank(primaryVendor.getMobileNo())) pv.put("mobileNo", primaryVendor.getMobileNo());
		if (StringUtils.isNotBlank(primaryVendor.getUserCategory())) pv.put("userCategory", primaryVendor.getUserCategory());
		if (StringUtils.isNotBlank(primaryVendor.getSpecialCategory())) pv.put("specialCategory", primaryVendor.getSpecialCategory());
		if (!pv.isEmpty()) {
			additional.put("primaryVendor", pv);
			detail.setAdditionalInfo(additional);
		}
	}

	/**
	 * Populates any blank fields on {@code target} from {@code additionalInfo.primaryVendor}
	 * when {@code egov-user} profile fields are missing.
	 *
	 * @param target         enriched primary {@link VendorDetail}
	 * @param additionalInfo application {@code additionalInfo} map
	 */
	@SuppressWarnings("unchecked")
	private void applyAdditionalInfoFallback(VendorDetail target, Object additionalInfo) {
		if (target == null || !(additionalInfo instanceof Map)) {
			return;
		}
		Object pvObj = ((Map<String, Object>) additionalInfo).get("primaryVendor");
		if (!(pvObj instanceof Map)) {
			return;
		}
		Map<String, Object> pv = (Map<String, Object>) pvObj;
		if (StringUtils.isBlank(target.getName()) && pv.get("name") != null) target.setName(pv.get("name").toString());
		if (StringUtils.isBlank(target.getFatherName()) && pv.get("fatherName") != null) target.setFatherName(pv.get("fatherName").toString());
		if (StringUtils.isBlank(target.getDob()) && pv.get("dob") != null) target.setDob(pv.get("dob").toString());
		if (target.getGender() == null && pv.get("gender") != null && !pv.get("gender").toString().isEmpty()) {
			target.setGender(pv.get("gender").toString().charAt(0));
		}
		if (StringUtils.isBlank(target.getEmailId()) && pv.get("emailId") != null) target.setEmailId(pv.get("emailId").toString());
		if (StringUtils.isBlank(target.getMobileNo()) && pv.get("alternateMobileNo") != null) target.setMobileNo(pv.get("alternateMobileNo").toString());
		if (StringUtils.isBlank(target.getUserCategory()) && pv.get("userCategory") != null) target.setUserCategory(pv.get("userCategory").toString());
		if (StringUtils.isBlank(target.getSpecialCategory()) && pv.get("specialCategory") != null) target.setSpecialCategory(pv.get("specialCategory").toString());
	}

	/**
	 * Verifies that any client-supplied {@code permanentAddressId} or
	 * {@code correspondenceAddressId} belongs to {@code vendorUuid} in {@code egov-user}.
	 *
	 * @param requestInfo standard UPYOG request metadata
	 * @param detail      street-vending application detail
	 * @param vendorUuid  resolved primary vendor UUID
	 * @param tenantId    tenant identifier
	 */
	private void validateAddressOwnership(RequestInfo requestInfo, StreetVendingDetail detail,
			String vendorUuid, String tenantId) {
		List<Long> idsToCheck = new ArrayList<>();
		if (detail.getPermanentAddressId() != null) {
			idsToCheck.add(detail.getPermanentAddressId());
		}
		if (detail.getCorrespondenceAddressId() != null) {
			idsToCheck.add(detail.getCorrespondenceAddressId());
		}
		if (idsToCheck.isEmpty()) {
			return;
		}
		Map<Long, AddressV2> fetched = userIdentityResolutionService.fetchAddressesByIds(requestInfo, idsToCheck, tenantId);
		for (Long id : idsToCheck) {
			AddressV2 addr = fetched.get(id);
			if (addr == null || StringUtils.isBlank(addr.getUuid()) || !addr.getUuid().equals(vendorUuid)) {
				throw new CustomException(StreetVendingConstants.ADDRESS_OWNERSHIP_FAILED,
						"Address ID " + id + " does not belong to the vendor user");
			}
		}
	}

}
