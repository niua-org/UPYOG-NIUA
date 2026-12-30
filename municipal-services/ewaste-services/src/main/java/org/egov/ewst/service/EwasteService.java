package org.egov.ewst.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.egov.ewst.models.EwasteDetails;
import org.egov.ewst.models.Applicant;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.EwasteApplication;
import org.egov.ewst.models.EwasteApplicationSearchCriteria;
import org.egov.ewst.models.EwasteRegistrationRequest;
import org.egov.ewst.models.enums.Status;
import org.egov.ewst.models.user.User;
import org.egov.ewst.producer.Producer;
import org.egov.ewst.repository.EwasteApplicationRepository;
import org.egov.ewst.user.mapper.UserAddressMapper;
import org.egov.ewst.user.model.AddressV2;
import org.egov.ewst.user.service.UserIdentityResolutionService;
import org.egov.ewst.util.EwasteConstants;
import org.egov.ewst.validator.EwasteRequestValidator;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

/**
 * Service class for managing Ewaste applications.
 * This class handles the creation, update, and search operations for Ewaste applications.
 */
@Service
@Slf4j
public class EwasteService {

	private final Producer producer;
	private final EwasteConfiguration config;
	private final EnrichmentService enrichmentService;
	private final EwasteRequestValidator validator;
	private final WorkflowService wfService;
	private final EwasteApplicationRepository ewasteApplicationRepository;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;
	private final EwasteEncryptionService encryptionService;
	private final ObjectMapper objectMapper;

	/**
	 * Constructs {@link EwasteService} with all required collaborators.
	 *
	 * @param producer                      Kafka producer
	 * @param config                        service configuration
	 * @param enrichmentService             application enrichment service
	 * @param validator                     request validator
	 * @param wfService                     workflow service
	 * @param ewasteApplicationRepository   application repository
	 * @param userIdentityResolutionService user and address resolution service
	 * @param userAddressMapper             user and address DTO mapper
	 * @param ewasteEncryptionService       encryption/decryption service
	 * @param objectMapper                  JSON object mapper
	 */
	public EwasteService(Producer producer, EwasteConfiguration config, EnrichmentService enrichmentService,
			EwasteRequestValidator validator, WorkflowService wfService,
			EwasteApplicationRepository ewasteApplicationRepository,
			UserIdentityResolutionService userIdentityResolutionService,
			UserAddressMapper userAddressMapper,
			EwasteEncryptionService encryptionService,
			ObjectMapper objectMapper) {
		this.producer = producer;
		this.config = config;
		this.enrichmentService = enrichmentService;
		this.validator = validator;
		this.wfService = wfService;
		this.ewasteApplicationRepository = ewasteApplicationRepository;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
		this.encryptionService = encryptionService;
		this.objectMapper = objectMapper;
	}

	/**
	 * Creates a new Ewaste application request.
	 * Validates, enriches, and pushes the request to the Kafka topic.
	 *
	 * @param ewasteRegistrationRequest The Ewaste registration request.
	 * @return A list of created Ewaste applications.
	 */
	public List<EwasteApplication> createEwasteRequest(EwasteRegistrationRequest ewasteRegistrationRequest) {

		validator.validateCreateRequest(ewasteRegistrationRequest);
		enrichmentService.enrichEwasteApplication(ewasteRegistrationRequest);
		wfService.updateWorkflowStatus(ewasteRegistrationRequest);
		for (EwasteApplication app : ewasteRegistrationRequest.getEwasteApplication()) {
			if (StringUtils.isNotBlank(app.getAlternateMobileNo())) {
				app.setAlternateMobileNo(encryptionService.encrypt(app.getAlternateMobileNo(), app.getTenantId()));
			}
			if (app.getApplicant() != null) {
				try {
					String applicantJson = objectMapper.writeValueAsString(app.getApplicant());
					app.setAdditionalInfo(encryptionService.encrypt(applicantJson, app.getTenantId()));
				} catch (Exception ex) {
					log.warn("Failed to serialize applicant for additionalInfo encryption: {}", ex.getMessage());
				}
			}
		}
		producer.push(config.getCreateEwasteTopic(), ewasteRegistrationRequest);
		boolean needsUserEnrichment = false;
		for (EwasteApplication app : ewasteRegistrationRequest.getEwasteApplication()) {
			app.setAlternateMobileNo(null);
			app.setAdditionalInfo(null);
			if (app.getApplicant() == null || app.getAddress() == null) {
				needsUserEnrichment = true;
			}
		}
		if (needsUserEnrichment && !ewasteRegistrationRequest.getEwasteApplication().isEmpty()) {
			String tenantId = ewasteRegistrationRequest.getEwasteApplication().get(0).getTenantId();
			enrichApplicationsWithUsers(ewasteRegistrationRequest.getRequestInfo(),
					ewasteRegistrationRequest.getEwasteApplication(), tenantId, true);
		}

		return ewasteRegistrationRequest.getEwasteApplication();
	}

	/**
	 * Searches for Ewaste applications based on the provided criteria.
	 *
	 * @param requestInfo The request information.
	 * @param ewasteApplicationSearchCriteria The search criteria.
	 * @return A list of matching Ewaste applications.
	 */
	public List<EwasteApplication> searchEwasteApplications(RequestInfo requestInfo,
			EwasteApplicationSearchCriteria ewasteApplicationSearchCriteria) {

		if (requestInfo != null && requestInfo.getUserInfo() != null
				&& EwasteConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
			ewasteApplicationSearchCriteria.setUserUuid(requestInfo.getUserInfo().getUuid());
			ewasteApplicationSearchCriteria.setMobileNumber(null);
		}

		if (StringUtils.isNotBlank(ewasteApplicationSearchCriteria.getMobileNumber())
				&& CollectionUtils.isEmpty(ewasteApplicationSearchCriteria.getUserUuids())) {
			List<String> resolvedUuids = userIdentityResolutionService.findUserUuidsByMobile(
					requestInfo, ewasteApplicationSearchCriteria.getMobileNumber(),
					ewasteApplicationSearchCriteria.getTenantId());
			if (resolvedUuids.isEmpty()) {
				return new ArrayList<>();
			}
			ewasteApplicationSearchCriteria.setUserUuids(resolvedUuids);
		}
		List<EwasteApplication> applications = ewasteApplicationRepository
				.getApplication(ewasteApplicationSearchCriteria);

		if (CollectionUtils.isEmpty(applications))
			return new ArrayList<>();

		boolean hasLocalityFilter = !CollectionUtils.isEmpty(ewasteApplicationSearchCriteria.getLocality());
		enrichApplicationsWithUsers(requestInfo, applications, ewasteApplicationSearchCriteria.getTenantId(),
				hasLocalityFilter);
		if (hasLocalityFilter) {
			Set<String> targetLocalities = ewasteApplicationSearchCriteria.getLocality().stream()
					.filter(StringUtils::isNotBlank)
					.map(s -> s.replaceAll("[\\[\\]\"]", "").trim())
					.filter(StringUtils::isNotBlank)
					.collect(Collectors.toSet());
			if (!targetLocalities.isEmpty()) {
				applications = applications.stream()
						.filter(app -> app.getAddress() != null
								&& app.getAddress().getLocality() != null
								&& targetLocalities.contains(app.getAddress().getLocality().getCode()))
						.collect(Collectors.toList());
			}
		}
		return applications.stream().map(this::toSummaryApplication).collect(Collectors.toList());
	}

	/**
	 * Searches for detailed Ewaste applications, requiring {@code requestId} for non-draft searches.
	 *
	 * @param requestInfo                     The request information.
	 * @param ewasteApplicationSearchCriteria The search criteria.
	 * @return A list of matching detailed Ewaste applications.
	 */
	public List<EwasteApplication> searchEwasteApplicationDetails(RequestInfo requestInfo,
			EwasteApplicationSearchCriteria ewasteApplicationSearchCriteria) {
		if (ewasteApplicationSearchCriteria == null
				|| StringUtils.isBlank(ewasteApplicationSearchCriteria.getRequestId())) {
			throw new CustomException(EwasteConstants.INVALID_SEARCH_CRITERIA,
					"requestId is required for detail search");
		}
		if (requestInfo != null && requestInfo.getUserInfo() != null
				&& EwasteConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
			ewasteApplicationSearchCriteria.setUserUuid(requestInfo.getUserInfo().getUuid());
			ewasteApplicationSearchCriteria.setMobileNumber(null);
		}
		if (StringUtils.isNotBlank(ewasteApplicationSearchCriteria.getMobileNumber())
				&& CollectionUtils.isEmpty(ewasteApplicationSearchCriteria.getUserUuids())) {
			List<String> resolvedUuids = userIdentityResolutionService.findUserUuidsByMobile(
					requestInfo, ewasteApplicationSearchCriteria.getMobileNumber(),
					ewasteApplicationSearchCriteria.getTenantId());
			if (resolvedUuids.isEmpty()) {
				return new ArrayList<>();
			}
			ewasteApplicationSearchCriteria.setUserUuids(resolvedUuids);
		}
		List<EwasteApplication> applications = ewasteApplicationRepository
				.getApplication(ewasteApplicationSearchCriteria);
		if (CollectionUtils.isEmpty(applications)) {
			return new ArrayList<>();
		}
		enrichApplicationsWithUsers(requestInfo, applications, ewasteApplicationSearchCriteria.getTenantId(), true);
		return applications;
	}

	/**
	 * Projects a full {@link EwasteApplication} into a lightweight summary for {@code /_search}.
	 *
	 * @param app the enriched application
	 * @return summary {@link EwasteApplication} with requestId, requestStatus, and applicant name/mobile
	 */
	private EwasteApplication toSummaryApplication(EwasteApplication app) {
		Applicant summaryApplicant = null;
		if (app.getApplicant() != null) {
			summaryApplicant = Applicant.builder()
					.applicantName(app.getApplicant().getApplicantName())
					.mobileNumber(app.getApplicant().getMobileNumber())
					.build();
		}
		return EwasteApplication.builder()
				.id(app.getId())
				.tenantId(app.getTenantId())
				.requestId(app.getRequestId())
				.requestStatus(app.getRequestStatus())
				.applicant(summaryApplicant)
				.build();
	}

	private void mergeMissingApplicantFields(EwasteApplication app, Applicant fallback) {
		if (fallback == null) {
			return;
		}
		if (app.getApplicant() == null) {
			app.setApplicant(fallback);
			return;
		}
		Applicant target = app.getApplicant();
		if (StringUtils.isBlank(target.getApplicantName())) {
			target.setApplicantName(fallback.getApplicantName());
		}
		if (StringUtils.isBlank(target.getMobileNumber())) {
			target.setMobileNumber(fallback.getMobileNumber());
		}
		if (StringUtils.isBlank(target.getEmailId())) {
			target.setEmailId(fallback.getEmailId());
		}
		if (StringUtils.isBlank(target.getAltMobileNumber())) {
			target.setAltMobileNumber(fallback.getAltMobileNumber());
		}
		if (StringUtils.isBlank(target.getGender())) {
			target.setGender(fallback.getGender());
		}
	}

	/**
	 * Batch-enriches a page of {@link EwasteApplication} records with citizen identity and, when
	 * {@code includeDetails} is {@code true}, address and decrypted PII details.
	 *
	 * @param requestInfo    the request metadata
	 * @param applications   the list of applications to enrich
	 * @param tenantId       the tenant identifier
	 * @param includeDetails {@code true} to fetch addresses and decrypt PII; {@code false} for summary search
	 */
	private void enrichApplicationsWithUsers(RequestInfo requestInfo, List<EwasteApplication> applications,
			String tenantId, boolean includeDetails) {
		Set<String> userUuids = applications.stream()
				.map(EwasteApplication::getUserUuid)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toSet());
		if (userUuids.isEmpty()) {
			return;
		}
		String effectiveTenantId = StringUtils.isNotBlank(tenantId) ? tenantId : applications.get(0).getTenantId();
		try {
			Map<String, User> usersByUuid = userIdentityResolutionService.fetchUsersByUuids(
					requestInfo, userUuids, effectiveTenantId);
			Map<Long, AddressV2> addressesById = includeDetails
					? userIdentityResolutionService.fetchAddressesByUuids(requestInfo, userUuids, effectiveTenantId)
					: Collections.emptyMap();

			for (EwasteApplication app : applications) {
				if (StringUtils.isNotBlank(app.getUserUuid())) {
					User user = usersByUuid.get(app.getUserUuid());
					if (user != null) {
						app.setApplicant(userAddressMapper.toApplicant(app.getId(), user));
					}
				}
				if (includeDetails && app.getAddressId() != null) {
					AddressV2 addr = addressesById.get(app.getAddressId());
					if (addr == null) {
						addr = userIdentityResolutionService.fetchAddressById(
								requestInfo, app.getAddressId(), effectiveTenantId);
					}
					if (addr != null) {
						app.setAddress(userAddressMapper.toEwasteAddress(addr));
					}
				}
				if (!includeDetails) {
					continue;
				}
			}
			if (!includeDetails) {
				return;
			}
			List<String> ciphers = new ArrayList<>();
			for (EwasteApplication app : applications) {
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
			for (EwasteApplication app : applications) {
				if (StringUtils.isNotBlank(app.getAlternateMobileNo())) {
					app.setAlternateMobileNo(idx < decrypted.size() ? decrypted.get(idx++) : null);
				}
				if (app.getAdditionalInfo() instanceof String cipher && StringUtils.isNotBlank(cipher)) {
					String decryptedJson = idx < decrypted.size() ? decrypted.get(idx++) : null;
					if (StringUtils.isNotBlank(decryptedJson)) {
						try {
							Applicant fallback = objectMapper.readValue(
									decryptedJson, Applicant.class);
							mergeMissingApplicantFields(app, fallback);
						} catch (Exception ex) {
							log.warn("Failed to parse decrypted additionalInfo: {}", ex.getMessage());
						}
					}
					app.setAdditionalInfo(null);
				}
			}
		} catch (Exception ex) {
			log.warn("Failed to batch-enrich ewaste applications from egov-user, falling back to legacy columns: {}",
					ex.getMessage());
		}
	}

	/**
	 * Updates an existing Ewaste application request.
	 * Validates, updates, and pushes the updated request to the Kafka topic.
	 *
	 * @param ewasteRegistrationRequest The Ewaste registration request.
	 * @return The updated Ewaste application.
	 */
	public EwasteApplication updateEwasteRequest(EwasteRegistrationRequest ewasteRegistrationRequest) {

		EwasteApplication payloadApplication = ewasteRegistrationRequest.getEwasteApplication().get(0);
		EwasteApplication existingApplication = validator.validateApplicationExistence(payloadApplication);
		validateUpdateAuthorization(ewasteRegistrationRequest.getRequestInfo(), existingApplication);

		existingApplication.setTransactionId(payloadApplication.getTransactionId());
		if (StringUtils.isNotBlank(payloadApplication.getPaymentMode())) {
			existingApplication.setPaymentMode(payloadApplication.getPaymentMode());
		}
		existingApplication.setPickUpDate(payloadApplication.getPickUpDate());
		existingApplication.setFinalAmount(payloadApplication.getFinalAmount());
		if (!CollectionUtils.isEmpty(payloadApplication.getEwasteDetails())
				&& hasEwasteDetailsChanged(existingApplication.getEwasteDetails(),
						payloadApplication.getEwasteDetails())) {
			if (!Status.NEWREQUEST.toString().equalsIgnoreCase(existingApplication.getRequestStatus())
					&& !EwasteConstants.STATUS_REQUEST_CREATED.equalsIgnoreCase(existingApplication.getRequestStatus())) {
				throw new CustomException(EwasteConstants.INVALID_SEARCH_CRITERIA,
						"Products can only be updated when the request is in initial state");
			}
			existingApplication.setEwasteDetails(payloadApplication.getEwasteDetails());
			if (StringUtils.isNotBlank(payloadApplication.getCalculatedAmount())) {
				existingApplication.setCalculatedAmount(payloadApplication.getCalculatedAmount());
			}
		}
		if (!CollectionUtils.isEmpty(existingApplication.getEwasteDetails())) {
			for (EwasteDetails detail : existingApplication.getEwasteDetails()) {
				if (StringUtils.isBlank(detail.getId())) {
					detail.setId(UUID.randomUUID().toString());
				}
			}
		}
		applyWorkflowAction(existingApplication, payloadApplication.getWorkflow().getAction());

		existingApplication.setWorkflow(payloadApplication.getWorkflow());
		existingApplication.getAuditDetails()
				.setLastModifiedBy(ewasteRegistrationRequest.getRequestInfo().getUserInfo().getUuid());
		existingApplication.getAuditDetails().setLastModifiedTime(System.currentTimeMillis());

		ewasteRegistrationRequest.setEwasteApplication(Collections.singletonList(existingApplication));
		wfService.updateWorkflowStatus(ewasteRegistrationRequest);
		producer.push(config.getUpdateEwasteTopic(), ewasteRegistrationRequest);
		return existingApplication;
	}

	private void applyWorkflowAction(EwasteApplication existingApplication, String action) {
		if ("VERIFYPRODUCT".equals(action)) {
			existingApplication.setRequestStatus(Status.PRODUCTVERIFIED.toString());
			return;
		}
		if ("SENDPICKUPALERT".equals(action)) {
			existingApplication.setRequestStatus(Status.COMPLETIONPENDING.toString());
			return;
		}
		if ("REJECT".equals(action)) {
			existingApplication.setRequestStatus(Status.REJECTED.toString());
			return;
		}
		if ("COMPLETEREQUEST".equals(action)) {
			existingApplication.setRequestStatus(Status.REQUESTCOMPLETED.toString());
		}
	}

	/**
	 * Ensures only authenticated employees can update e-waste request status, and citizens cannot
	 * modify other citizens' applications.
	 *
	 * @param requestInfo         request metadata containing caller {@code userInfo}
	 * @param existingApplication persisted application being updated
	 */
	private void validateUpdateAuthorization(RequestInfo requestInfo, EwasteApplication existingApplication) {
		var caller = requestInfo != null ? requestInfo.getUserInfo() : null;
		if (caller == null || StringUtils.isBlank(caller.getUuid())) {
			throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
					"Authenticated user is required to update request");
		}
		if (EwasteConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(caller.getType())) {
			if (StringUtils.isNotBlank(existingApplication.getUserUuid())
					&& !Objects.equals(existingApplication.getUserUuid(), caller.getUuid())) {
				throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
						"Citizen cannot update another citizen's application");
			}
			throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
					"Only employees can update e-waste request status");
		}
		if (StringUtils.isNotBlank(caller.getType())
				&& !EwasteConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(caller.getType())) {
			throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
					"Only employees can update e-waste request status");
		}
	}

	/**
	 * Checks whether the incoming e-waste product details differ from the existing persisted items.
	 *
	 * @param existingDetails existing persisted product details
	 * @param payloadDetails  incoming product details from the update payload
	 * @return {@code true} if any product count or field differs, {@code false} otherwise
	 */
	private boolean hasEwasteDetailsChanged(List<EwasteDetails> existingDetails,
			List<EwasteDetails> payloadDetails) {
		if (existingDetails == null || payloadDetails == null
				|| existingDetails.size() != payloadDetails.size()) {
			return true;
		}
		List<String> existingNormalized = existingDetails.stream()
				.map(this::normalizeDetailKey)
				.sorted()
				.collect(Collectors.toList());
		List<String> payloadNormalized = payloadDetails.stream()
				.map(this::normalizeDetailKey)
				.sorted()
				.collect(Collectors.toList());
		return !existingNormalized.equals(payloadNormalized);
	}

	private String normalizeDetailKey(EwasteDetails detail) {
		return Objects.toString(detail.getProductId(), "") + "|"
				+ Objects.toString(detail.getProductName(), "") + "|"
				+ Objects.toString(detail.getQuantity(), "") + "|"
				+ Objects.toString(detail.getPrice(), "");
	}

}
