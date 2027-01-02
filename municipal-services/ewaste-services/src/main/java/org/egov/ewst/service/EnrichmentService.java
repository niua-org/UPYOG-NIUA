package org.egov.ewst.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.AuditDetails;
import org.egov.ewst.models.EwasteApplication;
import org.egov.ewst.models.EwasteDetails;
import org.egov.ewst.models.EwasteRegistrationRequest;
import org.egov.ewst.models.enums.Status;
import org.egov.ewst.models.user.User;
import org.egov.ewst.user.mapper.UserAddressMapper;
import org.egov.ewst.user.model.AddressV2;
import org.egov.ewst.user.service.UserIdentityResolutionService;
import org.egov.ewst.util.EwasteUtil;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

/**
 * Service class responsible for enriching Ewaste application data.
 * This class contains methods to enrich the Ewaste application with necessary details
 * such as unique IDs, audit details, and request status.
 */
@Service
public class EnrichmentService {

	private final EwasteConfiguration config;
	private final EwasteUtil ewasteUtil;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;

	/**
	 * Constructs {@link EnrichmentService} with configuration, utility, and user/address resolution collaborators.
	 *
	 * @param config                        service configuration
	 * @param ewasteUtil                    e-waste utility helper
	 * @param userIdentityResolutionService user and address resolution service
	 * @param userAddressMapper             user and address DTO mapper
	 */
	public EnrichmentService(EwasteConfiguration config, EwasteUtil ewasteUtil,
			UserIdentityResolutionService userIdentityResolutionService, UserAddressMapper userAddressMapper) {
		this.config = config;
		this.ewasteUtil = ewasteUtil;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
	}

	/**
	 * Enriches the Ewaste application with necessary details.
	 * This method sets unique IDs, audit details, and request status for the Ewaste application.
	 *
	 * @param ewasteRegistrationRequest The Ewaste registration request containing the application details.
	 */
	public void enrichEwasteApplication(EwasteRegistrationRequest ewasteRegistrationRequest) {

		List<String> customIds = ewasteUtil.getIdList(ewasteRegistrationRequest.getRequestInfo(),
				ewasteRegistrationRequest.getEwasteApplication().get(0).getTenantId(), config.getEwasteIdGenName(),
				config.getEwasteIdGenFormat(), 1);

		EwasteApplication eApplication = ewasteRegistrationRequest.getEwasteApplication().get(0);

		// Validate caller authorization and resolve/create userUuid and addressId in egov-user
		String mobileNumber = eApplication.getApplicant() != null ? eApplication.getApplicant().getMobileNumber() : null;
		String applicantName = eApplication.getApplicant() != null ? eApplication.getApplicant().getApplicantName() : null;
		String authorizedUuid = userIdentityResolutionService.validateCallerAuthorization(
				ewasteRegistrationRequest.getRequestInfo(), eApplication.getUserUuid(), mobileNumber, applicantName,
				eApplication.getTenantId());

		User userInput = userAddressMapper.toUserInput(eApplication.getApplicant());
		AddressV2 addressInput = userAddressMapper.toAddressV2Input(eApplication.getAddress(), eApplication.getTenantId());
		String resolvedUserUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
				ewasteRegistrationRequest.getRequestInfo(),
				authorizedUuid,
				userInput,
				addressInput,
				eApplication.getTenantId(),
				config.isUserAutoCreate());
		eApplication.setUserUuid(resolvedUserUuid);

		Long existingAddressId = eApplication.getAddressId();
		if (existingAddressId == null && eApplication.getAddress() != null
				&& StringUtils.isNumeric(eApplication.getAddress().getAddressId())) {
			existingAddressId = Long.parseLong(eApplication.getAddress().getAddressId());
		}
		Long resolvedAddressId = userIdentityResolutionService.resolveOrCreateAddressId(
				ewasteRegistrationRequest.getRequestInfo(),
				existingAddressId,
				resolvedUserUuid,
				addressInput,
				eApplication.getTenantId(),
				config.isAddressAutoCreate());
		eApplication.setAddressId(resolvedAddressId);

		if (eApplication.getApplicant() != null) {
			if (StringUtils.isNotBlank(eApplication.getApplicant().getAltMobileNumber())
					&& StringUtils.isBlank(eApplication.getAlternateMobileNo())) {
				eApplication.setAlternateMobileNo(eApplication.getApplicant().getAltMobileNumber());
			}
		}

		AuditDetails auditDetails = AuditDetails.builder()
				.createdBy(ewasteRegistrationRequest.getRequestInfo().getUserInfo().getUuid())
				.createdTime(System.currentTimeMillis()).lastModifiedBy(null).lastModifiedTime(null).build();
		eApplication.setAuditDetails(auditDetails);
		eApplication.setId(UUID.randomUUID().toString());
		if (eApplication.getAddress() != null) {
			eApplication.getAddress().setRegistrationId(eApplication.getId());
			eApplication.getAddress().setId(UUID.randomUUID().toString());
			eApplication.getAddress().setAuditDetails(auditDetails);
		}
		if (eApplication.getApplicant() != null) {
			eApplication.getApplicant().setEwId(eApplication.getId());
			eApplication.getApplicant().setId(UUID.randomUUID().toString());
		}
		eApplication.setRequestId(customIds.get(0));
		eApplication.setRequestStatus(Status.NEWREQUEST.toString());
		for (EwasteDetails detail : eApplication.getEwasteDetails()) {
			detail.setId(UUID.randomUUID().toString());
		}
		if (!CollectionUtils.isEmpty(eApplication.getDocuments()))
			eApplication.getDocuments().forEach(doc -> {
				if (doc.getId() == null) {
					doc.setId(UUID.randomUUID().toString());
					doc.setActive(true);
					doc.setTenantId(eApplication.getTenantId());
					doc.setAuditDetails(eApplication.getAuditDetails());

				}
			});
	}

	/**
	 * Enriches the Ewaste application upon update.
	 * This method sets the last modified time and user for the Ewaste application.
	 *
	 * @param ewasteRegistrationRequest The Ewaste registration request containing the application details.
	 */
	public void enrichEwasteApplicationUponUpdate(EwasteRegistrationRequest ewasteRegistrationRequest) {
		ewasteRegistrationRequest.getEwasteApplication().get(0).getAuditDetails()
				.setLastModifiedTime(System.currentTimeMillis());
		ewasteRegistrationRequest.getEwasteApplication().get(0).getAuditDetails()
				.setLastModifiedBy(ewasteRegistrationRequest.getRequestInfo().getUserInfo().getUuid());
	}

}
