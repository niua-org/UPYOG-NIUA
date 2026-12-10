package org.egov.ptr.service;

import static org.egov.ptr.util.PTRConstants.ACTION_APPROVE;
import static org.egov.ptr.util.PTRConstants.NEW_PET_APPLICATION;
import static org.egov.ptr.util.PTRConstants.RENEW_PET_APPLICATION;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

import org.egov.common.contract.request.RequestInfo;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.models.workflow.State;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.egov.ptr.producer.Producer;
import org.egov.ptr.repository.PetRegistrationRepository;
import org.egov.ptr.user.service.PetIdentityService;
import org.egov.ptr.user.service.PetIdentityService.IdentitySnapshot;
import org.egov.ptr.validator.PetApplicationValidator;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;

import lombok.extern.slf4j.Slf4j;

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

		// Resolve the citizen in egov-user and keep copied identity out of the persisted payload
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
		return petRegistrationRequest.getPetRegistrationApplications();
	}

	/**
	 * Searches for pet registration applications based on search criteria.
	 *
	 * @param requestInfo The request information.
	 * @param petApplicationSearchCriteria The search criteria.
	 * @return List of matching pet registration applications.
	 */
	public List<PetRegistrationApplication> searchPtrApplications(RequestInfo requestInfo,
			PetApplicationSearchCriteria petApplicationSearchCriteria) {

		identityService.applyMobileUserFilter(petApplicationSearchCriteria, requestInfo);
		List<PetRegistrationApplication> applications = petRegistrationRepository
				.getApplications(petApplicationSearchCriteria);

		if (CollectionUtils.isEmpty(applications))
			return new ArrayList<>();

		identityService.enrich(applications, requestInfo, true);
		return applications.stream().map(identityService::toSummary).collect(Collectors.toList());
	}

	/**
	 * Returns full pet registration applications, including contact details, address and documents.
	 * The application number or ids are mandatory so a caller cannot pull every application in one call.
	 *
	 * @param requestInfo                  The request information.
	 * @param petApplicationSearchCriteria Criteria carrying applicationNumber, listOfApplicationNumbers or ids.
	 * @return List of matching applications with personal details from egov-user.
	 */
	public List<PetRegistrationApplication> detailSearchPtrApplications(RequestInfo requestInfo,
			PetApplicationSearchCriteria petApplicationSearchCriteria) {

		if (StringUtils.isBlank(petApplicationSearchCriteria.getApplicationNumber())
				&& CollectionUtils.isEmpty(petApplicationSearchCriteria.getListOfApplicationNumbers())
				&& CollectionUtils.isEmpty(petApplicationSearchCriteria.getIds())) {
			throw new CustomException(PTRConstants.PET_DETAIL_SEARCH_KEY_REQUIRED,
					PTRConstants.PET_DETAIL_SEARCH_KEY_REQUIRED_MESSAGE);
		}
		petApplicationSearchCriteria.setUserUuids(null);
		List<PetRegistrationApplication> applications = petRegistrationRepository
				.getApplications(petApplicationSearchCriteria);

		if (CollectionUtils.isEmpty(applications))
			return new ArrayList<>();

		identityService.enrich(applications, requestInfo, false);
		return applications;
	}

	/**
	 * Updates an existing pet registration application.
	 * Validates, updates workflow status, enriches, and triggers payment demand if applicable.
	 *
	 * @param petRegistrationRequest The request containing updated pet registration details.
	 * @return The updated pet registration application.
	 */
	public PetRegistrationApplication updatePtrApplication(PetRegistrationRequest petRegistrationRequest) {
		
		PetRegistrationApplication existingApplication = validator
				.validateApplicationExistence(petRegistrationRequest.getPetRegistrationApplications().get(0));
		identityService.enrich(Collections.singletonList(existingApplication), petRegistrationRequest.getRequestInfo(),
				false);
		existingApplication.setWorkflow(petRegistrationRequest.getPetRegistrationApplications().get(0).getWorkflow());
		petRegistrationRequest.setPetRegistrationApplications(Collections.singletonList(existingApplication));

		if (petRegistrationRequest.getPetRegistrationApplications().get(0).getWorkflow().getAction()
				.equals(ACTION_APPROVE)) {
			demandService.createDemand(petRegistrationRequest);
		}
		State state = wfService.updateWorkflowStatus(petRegistrationRequest);
		enrichmentService.enrichPetApplicationUponUpdate(state.getApplicationStatus(), petRegistrationRequest);
		producer.push(config.getUpdatePtrTopic(), petRegistrationRequest);
		return petRegistrationRequest.getPetRegistrationApplications().get(0);
	}

}
