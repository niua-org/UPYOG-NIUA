package org.upyog.cdwm.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import org.upyog.cdwm.web.models.CNDApplicantDetail;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.cdwm.service.CndEncryptionService;
import org.upyog.cdwm.service.UserAddressMapper;
import org.upyog.cdwm.service.UserIdentityResolutionService;
import org.upyog.cdwm.web.models.user.AddressV2;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.constants.CNDConstants;
import org.upyog.cdwm.repository.impl.CNDServiceRepositoryImpl;
import org.upyog.cdwm.service.CNDService;
import org.upyog.cdwm.service.CalculationService;
import org.upyog.cdwm.service.EnrichmentService;
import org.upyog.cdwm.service.UserService;
import org.upyog.cdwm.service.WorkflowService;
import org.upyog.cdwm.util.CNDServiceUtil;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.CNDApplicationRequest;
import org.upyog.cdwm.web.models.CNDServiceSearchCriteria;
import org.upyog.cdwm.web.models.DocumentDetail;
import org.upyog.cdwm.web.models.FacilityCenterDetail;
import org.upyog.cdwm.web.models.WasteTypeDetail;
import org.upyog.cdwm.web.models.user.User;
import org.upyog.cdwm.web.models.workflow.State;

import digit.models.coremodels.PaymentRequest;

/**
 * Core service implementation for CND Waste Management application creation,
 * search, detail search, encryption/decryption, workflow transitions, and updates.
 */
@Service
public class CNDServiceImpl implements CNDService {

    private static final Logger log = LoggerFactory.getLogger(CNDServiceImpl.class);

    private final EnrichmentService enrichmentService;
    private final WorkflowService workflowService;
    private final CalculationService calculationService;
    private final CNDServiceRepositoryImpl cndApplicationRepository;
    private final UserService userService;
    private final CNDConfiguration config;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final CndEncryptionService cndEncryptionService;
    private final UserAddressMapper userAddressMapper;

    public CNDServiceImpl(EnrichmentService enrichmentService, WorkflowService workflowService,
            CalculationService calculationService, CNDServiceRepositoryImpl cndApplicationRepository,
            UserService userService, CNDConfiguration config,
            UserIdentityResolutionService userIdentityResolutionService,
            CndEncryptionService cndEncryptionService,
            UserAddressMapper userAddressMapper) {
        this.enrichmentService = enrichmentService;
        this.workflowService = workflowService;
        this.calculationService = calculationService;
        this.cndApplicationRepository = cndApplicationRepository;
        this.userService = userService;
        this.config = config;
        this.userIdentityResolutionService = userIdentityResolutionService;
        this.cndEncryptionService = cndEncryptionService;
        this.userAddressMapper = userAddressMapper;
    }
	
    /**
     * Creates a new Construction and Demolition (CND) application request.
     *
     * @param cndApplicationRequest The request containing application details.
     * @return The created CND application details.
     */
    @Override
    public CNDApplicationDetail createConstructionAndDemolitionRequest(CNDApplicationRequest cndApplicationRequest) {
        log.info("Create CND application for tenantId: {}",
                cndApplicationRequest.getCndApplication() != null ? cndApplicationRequest.getCndApplication().getTenantId() : null);

        // Enrich the CND application request with necessary details
        CNDApplicationDetail detail = cndApplicationRequest.getCndApplication();
        if (userIdentityResolutionService != null) {
            userIdentityResolutionService.resolveAndValidateUserAndAddress(
                    cndApplicationRequest.getRequestInfo(), detail);
        }

        enrichmentService.enrichCreateCNDRequest(cndApplicationRequest);
        encryptApplicantInfoIntoAdditionalDetails(detail);
        detail.setApplicantMobileNumber(null);

        // Update the workflow status
        workflowService.updateWorkflowStatus(null, cndApplicationRequest);

        // Save the application details in the repository
        cndApplicationRepository.saveCNDApplicationDetail(cndApplicationRequest);

        // Hydrate applicantDetail and addressDetail on HTTP response for acknowledgement
        if (userIdentityResolutionService != null) {
            String resolvedUuid = org.springframework.util.StringUtils.hasText(detail.getUserUuid())
                    ? detail.getUserUuid() : detail.getApplicantDetailId();
            if (detail.getApplicantDetail() == null && org.springframework.util.StringUtils.hasText(resolvedUuid)) {
                try {
                    User user = userIdentityResolutionService.fetchUserByUuid(
                            cndApplicationRequest.getRequestInfo(), resolvedUuid, detail.getTenantId());
                    detail.setApplicantDetail(userService.convertUserToApplicantDetail(user));
                } catch (Exception ex) {
                    log.warn("Failed to hydrate applicantDetail on create response: {}", ex.getMessage());
                }
            }
            if (detail.getAddressDetail() == null && detail.getAddressId() != null && userAddressMapper != null) {
                try {
                    AddressV2 addr = userIdentityResolutionService.fetchAddressById(
                            cndApplicationRequest.getRequestInfo(), detail.getAddressId(), resolvedUuid, detail.getTenantId());
                    detail.setAddressDetail(userAddressMapper.toCNDAddressDetail(addr));
                } catch (Exception ex) {
                    log.warn("Failed to hydrate addressDetail on create response: {}", ex.getMessage());
                }
            }
        }

        return detail;
    }

	/**
	 * Fetches a list of CND application details based on the given search criteria.
	 * If user details are required, it enriches each application with user and address details.
	 *
	 * @param requestInfo              The request metadata containing user context.
	 * @param cndServiceSearchCriteria The criteria used for filtering CND applications.
	 * @return A list of CND application details, enriched with user and address data if requested.
	 */
    

    @Override
    public List<CNDApplicationDetail> getCNDApplicationDetails(RequestInfo requestInfo,
                                                               CNDServiceSearchCriteria cndServiceSearchCriteria) {
        return fetchAndScopeApplications(requestInfo, cndServiceSearchCriteria, false);
    }

    private List<CNDApplicationDetail> fetchAndScopeApplications(RequestInfo requestInfo,
                                                                 CNDServiceSearchCriteria cndServiceSearchCriteria,
                                                                 boolean includeFullDetails) {
        if (!scopeSearchCriteria(requestInfo, cndServiceSearchCriteria)) {
            return Collections.emptyList();
        }
        List<CNDApplicationDetail> applications = cndApplicationRepository.getCNDApplicationDetail(cndServiceSearchCriteria);

        // Enrich only if isUserDetailRequired is true
        if (!CollectionUtils.isEmpty(applications) && includeFullDetails) {
            enrichFullApplicationDetails(requestInfo, cndServiceSearchCriteria, applications);
            return applications;
        }

        return applications.stream()
                .map(app -> CNDApplicationDetail.builder()
                        .applicationNumber(app.getApplicationNumber())
                        .applicationType(app.getApplicationType())
                        .totalWasteQuantity(app.getTotalWasteQuantity())
                        .requestedPickupDate(app.getRequestedPickupDate())
                        .houseArea(app.getHouseArea())
                        .applicationStatus(app.getApplicationStatus())
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Enriches each CND application with waste type, document, facility center, and
     * cached {@code egov-user} applicant/address details for {@code _detailsearch}.
     *
     * @param requestInfo              request metadata containing caller context
     * @param cndServiceSearchCriteria search criteria used to fetch child details
     * @param applications             list of applications to enrich in place
     */
    private void enrichFullApplicationDetails(RequestInfo requestInfo,
                                              CNDServiceSearchCriteria cndServiceSearchCriteria,
                                              List<CNDApplicationDetail> applications) {
        List<WasteTypeDetail> wasteDetails = cndApplicationRepository.getCNDWasteTypeDetail(cndServiceSearchCriteria);
        List<DocumentDetail> documentDetails = cndApplicationRepository.getCNDDocumentDetail(cndServiceSearchCriteria);
        List<FacilityCenterDetail> facilityCenterDetails = cndApplicationRepository.getCNDFacilityCenterDetail(cndServiceSearchCriteria);

        Map<String, List<WasteTypeDetail>> wasteByAppId = wasteDetails.stream()
                .collect(Collectors.groupingBy(WasteTypeDetail::getApplicationId));
        Map<String, List<DocumentDetail>> docsByAppId = documentDetails.stream()
                .collect(Collectors.groupingBy(DocumentDetail::getApplicationId));
        Map<String, List<FacilityCenterDetail>> facilityByAppId = facilityCenterDetails.stream()
                .collect(Collectors.groupingBy(FacilityCenterDetail::getApplicationId));

        Map<String, User> userCache = new HashMap<>();
        for (CNDApplicationDetail application : applications) {
            application.setWasteTypeDetails(wasteByAppId.getOrDefault(application.getApplicationId(), Collections.emptyList()));
            application.setDocumentDetails(docsByAppId.getOrDefault(application.getApplicationId(), Collections.emptyList()));

            List<FacilityCenterDetail> facilityDetails = facilityByAppId.get(application.getApplicationId());
            if (facilityDetails != null && !facilityDetails.isEmpty()) {
                application.setFacilityCenterDetail(facilityDetails.get(0));
            }

            String userCacheKey = application.getApplicantDetailId() + "|" + application.getAddressDetailId();
            User user = userCache.computeIfAbsent(userCacheKey,
                    k -> userService.getUser(application.getApplicantDetailId(), application.getAddressDetailId(), application.getTenantId(), requestInfo));
            application.setApplicantDetail(userService.convertUserToApplicantDetail(user));
            application.setAddressDetail(userService.convertUserAddressToAddressDetail(user.getAddresses()));
            if (application.getApplicantDetail() != null) {
                application.getApplicantDetail().setAuditDetails(application.getAuditDetails());
                application.getApplicantDetail().setApplicationId(application.getApplicationId());
            }
            if (application.getAddressDetail() != null) {
                application.getAddressDetail().setApplicationId(application.getApplicationId());
            }
        }
    }



    /**
     * Retrieves the count of applications based on the given search criteria.
     *
     * @param cndServiceSearchCriteria The search criteria for counting applications.
     * @param requestInfo              The request information.
     * @return The count of applications matching the criteria.
     */
    @Override
    public Integer getApplicationsCount(CNDServiceSearchCriteria cndServiceSearchCriteria, RequestInfo requestInfo) {
        cndServiceSearchCriteria.setCountCall(true);
        if (!scopeSearchCriteria(requestInfo, cndServiceSearchCriteria)) {
            return 0;
        }
        return cndApplicationRepository.getCNDApplicationsCount(cndServiceSearchCriteria);
    }

    /**
     * Validates the caller and scopes {@link CNDServiceSearchCriteria} based on user type and roles.
     *
     * @param requestInfo              request metadata containing caller {@code UserInfo}
     * @param cndServiceSearchCriteria search criteria to scope in place
     * @return {@code true} if the search should proceed; {@code false} if an employee {@code mobileNumber}
     *         filter resolved to no matching users
     * @throws CustomException if the caller is unauthenticated, unauthorized, or missing a citizen UUID
     */
    private boolean scopeSearchCriteria(RequestInfo requestInfo, CNDServiceSearchCriteria cndServiceSearchCriteria) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(CNDConstants.ERR_UNAUTHORIZED, "Authentication required");
        }
        org.egov.common.contract.request.User caller = requestInfo.getUserInfo();
        cndServiceSearchCriteria.setUserUuids(null);
        cndServiceSearchCriteria.setCreatedBy(null);

        boolean hasNonCitizenRole = caller.getRoles() != null && caller.getRoles().stream()
                .anyMatch(r -> r != null && r.getCode() != null && !CNDConstants.CITIZEN.equalsIgnoreCase(r.getCode()));

        if (CNDConstants.CITIZEN.equalsIgnoreCase(caller.getType()) || !hasNonCitizenRole) {
            if (!org.springframework.util.StringUtils.hasText(caller.getUuid())) {
                throw new CustomException(CNDConstants.ERR_INVALID_USER_UUID, "Citizen UUID is required");
            }
            if (org.springframework.util.StringUtils.hasText(cndServiceSearchCriteria.getMobileNumber())) {
                throw new CustomException(CNDConstants.ERR_UNAUTHORIZED_SEARCH, "Citizen cannot search by mobile number");
            }
            cndServiceSearchCriteria.setUserUuids(Collections.singletonList(caller.getUuid()));
        } else if ("EMPLOYEE".equalsIgnoreCase(caller.getType())) {
            if (org.springframework.util.StringUtils.hasText(cndServiceSearchCriteria.getMobileNumber())
                    && userIdentityResolutionService != null) {
                List<String> matchedUuids = userIdentityResolutionService.fetchUserUuidsByMobile(
                        requestInfo, cndServiceSearchCriteria.getMobileNumber(), cndServiceSearchCriteria.getTenantId());
                if (CollectionUtils.isEmpty(matchedUuids)) {
                    return false;
                }
                cndServiceSearchCriteria.setUserUuids(matchedUuids);
                cndServiceSearchCriteria.setMobileNumber(null);
            }
        } else {
            throw new CustomException(CNDConstants.ERR_UNAUTHORIZED_SEARCH, "Unsupported user type for search");
        }
        return true;
    }

    /**
     * Adds filtering criteria to restrict results based on the requesting user's role.
     *
     * @param criteria    The search criteria.
     * @param requestInfo The request information.
     * @return Updated search criteria with filtering applied.
     */
    private CNDServiceSearchCriteria addCreatedByMeToCriteria(CNDServiceSearchCriteria criteria,
			RequestInfo requestInfo) {
		if (requestInfo.getUserInfo() == null) {
			log.info("Request info is null returning criteira");
			return criteria;
		}
		List<String> roles = new ArrayList<>();
		for (Role role : requestInfo.getUserInfo().getRoles()) {
			roles.add(role.getCode());
		}
		log.info("user roles for searching : {}", roles);
		/**
		 * Citizen can see booking details only booked by him
		 */
		List<String> uuids = new ArrayList<>();
		if (roles.contains(CNDConstants.CITIZEN)
				&& !StringUtils.isEmpty(requestInfo.getUserInfo().getUuid())) {
			if (!StringUtils.isEmpty(criteria.getMobileNumber())) {
				throw new CustomException("UNAUTHORIZED_SEARCH", "Citizen cannot search by mobile number");
			}
			uuids.add(requestInfo.getUserInfo().getUuid());
			criteria.setCreatedBy(uuids);
			log.debug("loading data of created and by me {}", uuids);
		}
		return criteria;
	}

	/**
	 * Updates the details of a CND application based on the provided request data.
	 *
	 * <p>
	 * This method processes a CND application update request. It validates the
	 * application number, updates workflow status, and handles payment requests if
	 * applicable.
	 * </p>
	 *
	 * <p>
	 * If no payment request is present, it updates the workflow status and enriches
	 * application data. If the action is "APPROVE," it triggers the demand creation
	 * process.
	 * </p>
	 *
	 * <p>
	 * If a payment request is provided, it updates the application status, modifies
	 * audit details, and persists the changes to the repository.
	 * </p>
	 *
	 * @param cndApplicationRequest The request containing application details.
	 * @param paymentRequest        The payment details, if applicable.
	 * @param applicationStatus     The new status to be set for the application.
	 * @return The updated CNDApplicationDetail, or null if the update fails.
	 * @throws CustomException If the application number is invalid.
	 */

	@Override
	public List<CNDApplicationDetail> getCNDApplicationDetailsWithFullInfo(RequestInfo requestInfo,
			CNDServiceSearchCriteria cndServiceSearchCriteria) {
		List<CNDApplicationDetail> applications = fetchAndScopeApplications(requestInfo, cndServiceSearchCriteria, true);
		if (CollectionUtils.isEmpty(applications)) {
			return applications;
		}
		enrichAddressesAndDecrypt(requestInfo, applications);
		return applications;
	}

	@SuppressWarnings("unchecked")
	private void encryptApplicantInfoIntoAdditionalDetails(CNDApplicationDetail detail) {
		if (cndEncryptionService == null || detail.getApplicantDetail() == null) {
			return;
		}
		CNDApplicantDetail applicant = detail.getApplicantDetail();
		String email = applicant.getEmailId();
		String altMobile = applicant.getAlternateMobileNumber();
		if (!org.springframework.util.StringUtils.hasText(email)
				&& !org.springframework.util.StringUtils.hasText(altMobile)) {
			return;
		}
		Map<String, Object> additionalMap = detail.getAdditionalDetails() instanceof Map
				? new HashMap<>((Map<String, Object>) detail.getAdditionalDetails())
				: new HashMap<>();
		if (org.springframework.util.StringUtils.hasText(email)) {
			additionalMap.put("emailId", cndEncryptionService.encrypt(email, detail.getTenantId()));
		}
		if (org.springframework.util.StringUtils.hasText(altMobile)) {
			additionalMap.put("alternateMobileNumber", cndEncryptionService.encrypt(altMobile, detail.getTenantId()));
		}
		detail.setAdditionalDetails(additionalMap);
	}

	@SuppressWarnings("unchecked")
	private void enrichAddressesAndDecrypt(RequestInfo requestInfo, List<CNDApplicationDetail> applications) {
		List<CNDApplicationDetail> emailApps = new ArrayList<>();
		List<String> emailCiphers = new ArrayList<>();
		List<CNDApplicationDetail> altMobileApps = new ArrayList<>();
		List<String> altMobileCiphers = new ArrayList<>();

		Map<Long, AddressV2> addressCache = new HashMap<>();
		for (CNDApplicationDetail app : applications) {
			if (app.getAddressId() != null && userIdentityResolutionService != null && userAddressMapper != null) {
				try {
					AddressV2 address = addressCache.get(app.getAddressId());
					if (address == null) {
						address = userIdentityResolutionService
								.fetchAddressById(requestInfo, app.getAddressId(), app.getUserUuid(), app.getTenantId());
						if (address != null) {
							addressCache.put(app.getAddressId(), address);
						}
					}
					app.setAddressDetail(userAddressMapper.toCNDAddressDetail(address));
				} catch (Exception ex) {
					log.warn("Failed to fetch addressId {} for application {}: {}",
							app.getAddressId(), app.getApplicationNumber(), ex.getMessage());
				}
			}
			Map<String, Object> additionalMap = null;
			if (app.getAdditionalDetails() instanceof Map) {
				additionalMap = new HashMap<>((Map<String, Object>) app.getAdditionalDetails());
			} else if (app.getAdditionalDetails() instanceof String
					&& org.springframework.util.StringUtils.hasText((String) app.getAdditionalDetails())) {
				try {
					additionalMap = new com.fasterxml.jackson.databind.ObjectMapper()
							.readValue((String) app.getAdditionalDetails(), Map.class);
				} catch (Exception ex) {
					log.warn("Failed to parse additionalDetails JSON for {}: {}", app.getApplicationNumber(), ex.getMessage());
				}
			}
			if (additionalMap != null) {
				Object encEmail = additionalMap.remove("emailId");
				Object encAltMobile = additionalMap.remove("alternateMobileNumber");
				if (encEmail instanceof String && org.springframework.util.StringUtils.hasText((String) encEmail)) {
					emailApps.add(app);
					emailCiphers.add((String) encEmail);
				}
				if (encAltMobile instanceof String && org.springframework.util.StringUtils.hasText((String) encAltMobile)) {
					altMobileApps.add(app);
					altMobileCiphers.add((String) encAltMobile);
				}
				app.setAdditionalDetails(additionalMap);
			}
		}
		if (!emailCiphers.isEmpty() && cndEncryptionService != null) {
			List<String> decryptedEmails = cndEncryptionService.decryptBatch(
					emailCiphers, applications.get(0).getTenantId(), requestInfo);
			for (int i = 0; i < emailApps.size() && i < decryptedEmails.size(); i++) {
				CNDApplicationDetail app = emailApps.get(i);
				if (app.getApplicantDetail() == null) {
					app.setApplicantDetail(new CNDApplicantDetail());
				}
				app.getApplicantDetail().setEmailId(decryptedEmails.get(i));
			}
		}
		if (!altMobileCiphers.isEmpty() && cndEncryptionService != null) {
			List<String> decryptedAltMobiles = cndEncryptionService.decryptBatch(
					altMobileCiphers, applications.get(0).getTenantId(), requestInfo);
			for (int i = 0; i < altMobileApps.size() && i < decryptedAltMobiles.size(); i++) {
				CNDApplicationDetail app = altMobileApps.get(i);
				if (app.getApplicantDetail() == null) {
					app.setApplicantDetail(new CNDApplicantDetail());
				}
				app.getApplicantDetail().setAlternateMobileNumber(decryptedAltMobiles.get(i));
			}
		}
	}

	/**
	 * Updates an existing CND application either via employee workflow transition or payment callback.
	 *
	 * <p>When {@code paymentRequest} is {@code null}, only {@code EMPLOYEE} callers with a non-{@code CITIZEN}
	 * role are permitted to update the application, and a non-null {@code workflow} is required.
	 * When {@code paymentRequest} is provided, the application status and audit details are updated
	 * for the payment flow.</p>
	 *
	 * @param cndApplicationRequest request containing the application number, workflow, and updated fields
	 * @param paymentRequest        payment callback request, or {@code null} for employee workflow updates
	 * @param applicationStatus     target status for payment updates, or {@code null} for workflow updates
	 * @return the updated {@link CNDApplicationDetail}, or {@code null} if the application is not found
	 * @throws CustomException if validation fails or the caller is unauthorized
	 */
	@Override
	public CNDApplicationDetail updateCNDApplicationDetails(CNDApplicationRequest cndApplicationRequest,
			PaymentRequest paymentRequest, String applicationStatus) {

		CNDApplicationDetail requestDetail = cndApplicationRequest.getCndApplication();
		if (requestDetail == null || !org.springframework.util.StringUtils.hasText(requestDetail.getApplicationNumber())) {
			throw new CustomException(CNDConstants.ERR_INVALID_BOOKING_CODE,
					"Application no not valid. Failed to update application status");
		}
		String applicationNumber = requestDetail.getApplicationNumber();
		log.info("Updating Application for Application no: {}", applicationNumber);

		// Fetch existing application details
		if (paymentRequest == null) {
			if (requestDetail.getWorkflow() == null) {
				throw new CustomException(CNDConstants.ERR_INVALID_APPLICATION, "Workflow is mandatory for updating application");
			}
			org.egov.common.contract.request.User caller = cndApplicationRequest.getRequestInfo() != null
					? cndApplicationRequest.getRequestInfo().getUserInfo()
					: null;
			boolean hasNonCitizenRole = caller != null && caller.getRoles() != null
					&& caller.getRoles().stream()
							.anyMatch(r -> r != null && r.getCode() != null && !CNDConstants.CITIZEN.equalsIgnoreCase(r.getCode()));
			if (caller == null || !"EMPLOYEE".equalsIgnoreCase(caller.getType()) || !hasNonCitizenRole) {
				throw new CustomException(CNDConstants.ERR_UNAUTHORIZED_UPDATE,
						"Only EMPLOYEE callers with a non-CITIZEN role can update CND application status");
			}
		}

		CNDApplicationDetail cndApplicationDetail = cndApplicationRepository
				.getCNDApplicationDetail(
						CNDServiceSearchCriteria.builder().applicationNumber(applicationNumber).build())
				.stream().findFirst().orElse(null);

		if (cndApplicationDetail == null) {
			log.warn("Application not found for applicationNumber: {}", applicationNumber);
			return null;
		}

		// If no payment request, update workflow status and process booking request
		if (paymentRequest == null) {
			requestDetail.setApplicationId(cndApplicationDetail.getApplicationId());
			requestDetail.setTenantId(cndApplicationDetail.getTenantId());
			requestDetail.setApplicantDetailId(cndApplicationDetail.getApplicantDetailId());
			requestDetail.setAddressDetailId(cndApplicationDetail.getAddressDetailId());
			requestDetail.setUserUuid(cndApplicationDetail.getUserUuid());
			requestDetail.setAddressId(cndApplicationDetail.getAddressId());
			if (requestDetail.getAdditionalDetails() == null) {
				requestDetail.setAdditionalDetails(cndApplicationDetail.getAdditionalDetails());
			}
			encryptApplicantInfoIntoAdditionalDetails(requestDetail);

			State state = workflowService.updateWorkflowStatus(null, cndApplicationRequest);
			if (state == null) {
				throw new CustomException("WORKFLOW_ERROR", "Workflow transition returned null state");
			}
			enrichmentService.enrichCNDApplicationUponUpdate(state.getApplicationStatus(), cndApplicationRequest);
			updateWasteAndDocumentDetails(cndApplicationRequest);

		} else {
			// Handle payment request updates
			log.info("Inside Payment application status update method For Application no: {}", applicationNumber );
			cndApplicationDetail.getAuditDetails()
					.setLastModifiedBy(paymentRequest.getRequestInfo().getUserInfo().getUuid());
			cndApplicationDetail.getAuditDetails().setLastModifiedTime(CNDServiceUtil.getCurrentTimestamp());
			cndApplicationDetail.setApplicationStatus(applicationStatus);
			
	        CNDApplicationRequest updatedRequestWithStatus = CNDApplicationRequest.builder()
	                .requestInfo(paymentRequest.getRequestInfo())
	                .cndApplication(cndApplicationDetail)
	                .build();

	        log.info("Updating CND Application payment scenario for applicationNumber: {}", applicationNumber);
	        cndApplicationRepository.updateCNDApplicationDetail(updatedRequestWithStatus);
	        return updatedRequestWithStatus.getCndApplication();
		}
		CNDApplicationRequest updatedCNDApplicationRequest = CNDApplicationRequest.builder()
				.requestInfo(cndApplicationRequest.getRequestInfo())
				.cndApplication(cndApplicationRequest.getCndApplication()).build();

		log.info("Updating CND Application for applicationNumber: {}", applicationNumber);
		cndApplicationRepository.updateCNDApplicationDetail(updatedCNDApplicationRequest);
		
		// If action is APPROVE, create demand
		if (CNDConstants.ACTION_APPROVE
			.equals(updatedCNDApplicationRequest.getCndApplication().getWorkflow().getAction())) {
	        calculationService.addCalculation(updatedCNDApplicationRequest);
			}

		return updatedCNDApplicationRequest.getCndApplication();
	}

	
	/**
	 * Processes waste type details and document details within a CND application request.
	 *
	 * <p>This method separates new and existing waste type details and document details.
	 * New records are assigned a unique identifier before being stored, while existing records
	 * are categorized for further processing. After processing, new records are saved in the database,
	 * and all details (new and existing) are merged and updated in the request object.</p>
	 *
	 * @param cndApplicationRequest The CND application request containing waste and document details.
	 */

	private void updateWasteAndDocumentDetails(CNDApplicationRequest cndApplicationRequest) {
	    List<WasteTypeDetail> newWasteDetails = new ArrayList<>();
	    List<WasteTypeDetail> existingWasteDetails = new ArrayList<>();
	    processWasteDetails(cndApplicationRequest, newWasteDetails, existingWasteDetails);
	    
	    List<DocumentDetail> newDocumentDetails = new ArrayList<>();
	    List<DocumentDetail> existingDocumentDetails = new ArrayList<>();
	    processDocumentDetails(cndApplicationRequest, newDocumentDetails, existingDocumentDetails);
	    
	    if (!newWasteDetails.isEmpty() || !newDocumentDetails.isEmpty()) {
	        cndApplicationRepository.saveCNDWasteAndDocumentDetail(newWasteDetails, newDocumentDetails, cndApplicationRequest.getCndApplication().getApplicationId());
	    }
	    
	    // Merge new and existing details before sending to Kafka
	    cndApplicationRequest.getCndApplication().setWasteTypeDetails(
	        Stream.concat(existingWasteDetails.stream(), newWasteDetails.stream()).toList()
	    );
	    cndApplicationRequest.getCndApplication().setDocumentDetails(
	        Stream.concat(existingDocumentDetails.stream(), newDocumentDetails.stream()).toList()
	    );
	}

	private void processWasteDetails(CNDApplicationRequest cndApplicationRequest, List<WasteTypeDetail> newWasteDetails, List<WasteTypeDetail> existingWasteDetails) {
	    List<WasteTypeDetail> wasteTypeDetails = cndApplicationRequest.getCndApplication().getWasteTypeDetails();
	    if (wasteTypeDetails != null) {
	        for (WasteTypeDetail wasteTypeDetail : wasteTypeDetails) {
	            if (wasteTypeDetail.getWasteTypeId() == null || wasteTypeDetail.getWasteTypeId().isEmpty()) {
	                wasteTypeDetail.setWasteTypeId(CNDServiceUtil.getRandomUUID());
	                wasteTypeDetail.setApplicationId(cndApplicationRequest.getCndApplication().getApplicationId());
	                newWasteDetails.add(wasteTypeDetail);
	            } else {
	                existingWasteDetails.add(wasteTypeDetail);
	            }
	        }
	    }
	}

	private void processDocumentDetails(CNDApplicationRequest cndApplicationRequest, List<DocumentDetail> newDocumentDetails, List<DocumentDetail> existingDocumentDetails) {
	    List<DocumentDetail> documentDetails = cndApplicationRequest.getCndApplication().getDocumentDetails();
	    if (documentDetails != null) {
	        for (DocumentDetail documentDetail : documentDetails) {
	            if (documentDetail.getDocumentDetailId() == null || documentDetail.getDocumentDetailId().isEmpty()) {
	                documentDetail.setDocumentDetailId(CNDServiceUtil.getRandomUUID());
	                documentDetail.setApplicationId(cndApplicationRequest.getCndApplication().getApplicationId());
	                newDocumentDetails.add(documentDetail);
	            } else {
	                existingDocumentDetails.add(documentDetail);
	            }
	        }
	    }
	}



	}
