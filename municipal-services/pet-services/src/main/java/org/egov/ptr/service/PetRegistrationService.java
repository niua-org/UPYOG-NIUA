package org.egov.ptr.service;

import static org.egov.ptr.util.PTRConstants.ACTION_APPROVE;
import static org.egov.ptr.util.PTRConstants.NEW_PET_APPLICATION;
import static org.egov.ptr.util.PTRConstants.RENEW_PET_APPLICATION;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.models.workflow.State;
import org.egov.ptr.producer.Producer;
import org.egov.ptr.repository.PetRegistrationRepository;
import org.egov.ptr.user.service.PetIdentityService;
import org.egov.ptr.user.service.PetIdentityService.IdentitySnapshot;
import org.egov.ptr.util.PTRConstants;
import org.egov.ptr.validator.PetApplicationValidator;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import lombok.extern.slf4j.Slf4j;

/** Orchestrates PET registration, workflow updates and caller-scoped application searches. */
@Slf4j
@Service
public class PetRegistrationService {

	@Autowired
	private Producer producer;

	@Autowired
	private PetConfiguration config;

	@Autowired
	private EnrichmentService enrichmentService;

	@Autowired
	private PetApplicationValidator validator;

	@Autowired
	private WorkflowService wfService;

	@Autowired
	private DemandService demandService;

	@Autowired
	private PetRegistrationRepository petRegistrationRepository;

	@Autowired
	private PetIdentityService identityService;

	/**
	 * Registers a new pet application request.
	 * Validates, enriches, updates workflow status, and pushes to the queue based on application type.
	 *
	 * @param petRegistrationRequest The request containing pet registration details.
	 * @return List of registered pet applications.
	 */
	public List<PetRegistrationApplication> registerPtrRequest(PetRegistrationRequest petRegistrationRequest) {

		validator.validatePetApplication(petRegistrationRequest);

		enrichmentService.enrichPetApplication(petRegistrationRequest);

		Map<PetRegistrationApplication, IdentitySnapshot> snapshots = new IdentityHashMap<>();
		petRegistrationRequest.getPetRegistrationApplications().forEach(application -> snapshots.put(application,
				identityService.resolveAndStrip(petRegistrationRequest.getRequestInfo(), application)));

		State state = wfService.updateWorkflowStatus(petRegistrationRequest);
		petRegistrationRequest.getPetRegistrationApplications().get(0).setStatus(state.getApplicationStatus());

		petRegistrationRequest.getPetRegistrationApplications().forEach(application -> {
			if (application.getApplicationType().equals(RENEW_PET_APPLICATION)) {
				producer.push(config.getRenewPtrTopic(), petRegistrationRequest);
			} else if (application.getApplicationType().equals(NEW_PET_APPLICATION)) {
				producer.push(config.getCreatePtrTopic(), petRegistrationRequest);
			}
		});

		petRegistrationRequest.getPetRegistrationApplications()
				.forEach(application -> identityService.restoreResponse(application, snapshots.get(application)));
		List<PetRegistrationApplication> applicationsToEnrich = petRegistrationRequest.getPetRegistrationApplications()
				.stream()
				.filter(app -> (StringUtils.isNotBlank(app.getUserUuid())
						&& (StringUtils.isBlank(app.getApplicantName()) || StringUtils.isBlank(app.getMobileNumber())))
						|| (app.getAddressId() != null && app.getAddress() == null))
				.toList();
		if (!applicationsToEnrich.isEmpty()) {
			identityService.enrich(applicationsToEnrich, petRegistrationRequest.getRequestInfo(), false);
		}
		return petRegistrationRequest.getPetRegistrationApplications();
	}

	/**
	 * Searches applications visible to the caller and returns summaries without contact details.
	 *
	 * @param requestInfo caller context
	 * @param petApplicationSearchCriteria tenant and search filters
	 * @return matching application summaries
	 */
	public List<PetRegistrationApplication> searchPtrApplications(RequestInfo requestInfo,
			PetApplicationSearchCriteria petApplicationSearchCriteria) {

		requireTenantId(petApplicationSearchCriteria);
		prepareSearchCriteria(petApplicationSearchCriteria, requestInfo);
		List<PetRegistrationApplication> applications = petRegistrationRepository
				.getApplications(petApplicationSearchCriteria);

		if (CollectionUtils.isEmpty(applications))
			return new ArrayList<>();

		identityService.enrich(applications, requestInfo, true);
		return applications.stream().map(identityService::toSummary).collect(Collectors.toList());
	}

	/**
	 * Counts applications matching the caller-scoped search filters.
	 *
	 * @param requestInfo caller context
	 * @param petApplicationSearchCriteria tenant and search filters
	 * @return number of matching applications
	 */
	public Integer countPtrApplications(RequestInfo requestInfo,
			PetApplicationSearchCriteria petApplicationSearchCriteria) {
		requireTenantId(petApplicationSearchCriteria);
		prepareSearchCriteria(petApplicationSearchCriteria, requestInfo);
		return petRegistrationRepository.getApplicationCount(petApplicationSearchCriteria);
	}

	/**
	 * Returns caller-scoped application details, including decrypted contacts.
	 *
	 * @param requestInfo caller context
	 * @param petApplicationSearchCriteria tenant and at least one application number or id
	 * @return matching application details
	 */
	public List<PetRegistrationApplication> detailSearchPtrApplications(RequestInfo requestInfo,
			PetApplicationSearchCriteria petApplicationSearchCriteria) {

		if (StringUtils.isBlank(petApplicationSearchCriteria.getApplicationNumber())
				&& CollectionUtils.isEmpty(petApplicationSearchCriteria.getListOfApplicationNumbers())
				&& CollectionUtils.isEmpty(petApplicationSearchCriteria.getIds())) {
			throw new CustomException(PTRConstants.PET_DETAIL_SEARCH_KEY_REQUIRED,
					PTRConstants.PET_DETAIL_SEARCH_KEY_REQUIRED_MESSAGE);
		}
		requireTenantId(petApplicationSearchCriteria);
		petApplicationSearchCriteria.setUserUuids(null);
		petApplicationSearchCriteria.setSearchFiltersPrepared(false);
		prepareSearchCriteria(petApplicationSearchCriteria, requestInfo, true);
		List<PetRegistrationApplication> applications = petRegistrationRepository
				.getApplications(petApplicationSearchCriteria);

		if (CollectionUtils.isEmpty(applications))
			return new ArrayList<>();

		User caller = requestInfo != null ? requestInfo.getUserInfo() : null;
		if (isCitizen(caller)) {
			applications = applications.stream()
					.filter(application -> identityService.isVisibleToCitizen(caller, application))
					.collect(Collectors.toList());
			if (CollectionUtils.isEmpty(applications)) {
				return new ArrayList<>();
			}
		}

		identityService.enrich(applications, requestInfo, false);
		identityService.decryptAdditionalInfo(applications, requestInfo);
		return applications;
	}

	/**
	 * Updates the workflow and persists the application before decrypting response contacts.
	 *
	 * @param petRegistrationRequest requested workflow transition and caller context
	 * @return updated application with authorized contact details
	 */
	public PetRegistrationApplication updatePtrApplication(PetRegistrationRequest petRegistrationRequest) {

		PetRegistrationApplication existingApplication = validator
				.validateApplicationExistence(petRegistrationRequest.getPetRegistrationApplications().get(0));
		identityService.enrich(Collections.singletonList(existingApplication), petRegistrationRequest.getRequestInfo(),
				false);
		requireApplicantDetailsForApprove(existingApplication,
				petRegistrationRequest.getPetRegistrationApplications().get(0).getWorkflow().getAction());
		existingApplication.setWorkflow(petRegistrationRequest.getPetRegistrationApplications().get(0).getWorkflow());
		petRegistrationRequest.setPetRegistrationApplications(Collections.singletonList(existingApplication));

		if (petRegistrationRequest.getPetRegistrationApplications().get(0).getWorkflow().getAction()
				.equals(ACTION_APPROVE)) {
			demandService.createDemand(petRegistrationRequest);
		}
		State state = wfService.updateWorkflowStatus(petRegistrationRequest);
		enrichmentService.enrichPetApplicationUponUpdate(state.getApplicationStatus(), petRegistrationRequest);
		producer.push(config.getUpdatePtrTopic(), petRegistrationRequest);
		identityService.decryptAdditionalInfo(petRegistrationRequest.getPetRegistrationApplications(),
				petRegistrationRequest.getRequestInfo());
		return petRegistrationRequest.getPetRegistrationApplications().get(0);
	}

	/** Rejects searches that do not identify a tenant. */
	private void requireTenantId(PetApplicationSearchCriteria criteria) {
		if (criteria == null || StringUtils.isBlank(criteria.getTenantId())) {
			throw new CustomException(PTRConstants.PET_SEARCH_TENANT_REQUIRED,
					PTRConstants.PET_SEARCH_TENANT_REQUIRED_MESSAGE);
		}
	}

	/** Applies caller scoping, pagination and mobile-to-user lookup once per search. */
	private void prepareSearchCriteria(PetApplicationSearchCriteria criteria, RequestInfo requestInfo) {
		prepareSearchCriteria(criteria, requestInfo, false);
	}

	/** Prepares search filters and disables pagination for detail requests with explicit keys. */
	private void prepareSearchCriteria(PetApplicationSearchCriteria criteria, RequestInfo requestInfo,
			boolean detailSearch) {
		if (criteria.isSearchFiltersPrepared()) {
			return;
		}
		scopeCitizenSearchCriteria(criteria, requestInfo);
		if (detailSearch) {
			criteria.setLimit(null);
			criteria.setOffset(null);
		} else {
			applyPaginationDefaults(criteria);
		}
		identityService.applyMobileUserFilter(criteria, requestInfo);
		criteria.setSearchFiltersPrepared(true);
	}

	/** Restricts citizen searches to the authenticated caller and their legacy mobile matches. */
	private void scopeCitizenSearchCriteria(PetApplicationSearchCriteria criteria, RequestInfo requestInfo) {
		User caller = requestInfo != null ? requestInfo.getUserInfo() : null;
		criteria.setCitizenOwnerUuid(null);
		criteria.setCitizenOwnerMobile(null);
		if (!isCitizen(caller)) {
			return;
		}
		if (StringUtils.isBlank(caller.getUuid())) {
			throw new CustomException("UNAUTHORIZED_USER_UUID", "Caller UUID is required for citizen search");
		}
		criteria.setCitizenOwnerUuid(caller.getUuid());
		criteria.setCitizenOwnerMobile(StringUtils.trimToNull(caller.getMobileNumber()));
		criteria.setMobileNumber(null);
	}

	/** Normalizes pagination and enforces the configured maximum page size. */
	private void applyPaginationDefaults(PetApplicationSearchCriteria criteria) {
		int limit = criteria.getLimit() != null ? criteria.getLimit() : config.getDefaultSearchLimit();
		int offset = criteria.getOffset() != null ? criteria.getOffset() : config.getDefaultSearchOffset();
		if (limit > config.getMaxSearchLimit()) {
			limit = config.getMaxSearchLimit();
		}
		if (limit < 1) {
			limit = config.getDefaultSearchLimit();
		}
		if (offset < 0) {
			offset = config.getDefaultSearchOffset();
		}
		criteria.setLimit(limit);
		criteria.setOffset(offset);
	}

	/** Identifies citizen callers using their roles or user type. */
	private boolean isCitizen(User caller) {
		if (caller == null || CollectionUtils.isEmpty(caller.getRoles())) {
			return PTRConstants.CITIZEN.equalsIgnoreCase(caller != null ? caller.getType() : null);
		}
		for (Role role : caller.getRoles()) {
			if (role != null && PTRConstants.CITIZEN.equalsIgnoreCase(role.getCode())) {
				return true;
			}
		}
		return PTRConstants.CITIZEN.equalsIgnoreCase(caller.getType());
	}

	/** Prevents approval when a linked citizen's required identity details could not be loaded. */
	private void requireApplicantDetailsForApprove(PetRegistrationApplication application, String workflowAction) {
		if (!ACTION_APPROVE.equals(workflowAction)) {
			return;
		}
		if (StringUtils.isBlank(application.getUserUuid())) {
			return;
		}
		if (StringUtils.isBlank(application.getApplicantName())
				|| StringUtils.isBlank(application.getMobileNumber())) {
			throw new CustomException(PTRConstants.USER_ENRICHMENT_FAILED,
					PTRConstants.USER_ENRICHMENT_FAILED_MESSAGE);
		}
	}

}