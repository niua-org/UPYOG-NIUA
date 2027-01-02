package org.upyog.sv.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.enums.VendorRelationshipType;
import org.upyog.sv.repository.IdGenRepository;
import org.upyog.sv.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.user.service.UserIdentityResolutionService;
import org.upyog.sv.util.StreetVendingUtil;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.VendorDetail;
import org.upyog.sv.web.models.common.AuditDetails;
import org.upyog.sv.web.models.idgen.IdResponse;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@SuppressWarnings({"java:S3437", "java:S2143"})
public class EnrichmentService {

	private final StreetVendingConfiguration config;
	private final IdGenRepository idGenRepository;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;

	public EnrichmentService(StreetVendingConfiguration config, IdGenRepository idGenRepository,
			UserIdentityResolutionService userIdentityResolutionService, UserAddressMapper userAddressMapper) {
		this.config = config;
		this.idGenRepository = idGenRepository;
		this.userIdentityResolutionService = userIdentityResolutionService;
		this.userAddressMapper = userAddressMapper;
	}

	public void enrichCreateStreetVendingRequest(StreetVendingRequest vendingRequest) {
		String applicationId = StreetVendingUtil.getRandonUUID();
		log.info("Enriching street vending aplication id :" + applicationId);

		StreetVendingDetail streetVendingDetail = vendingRequest.getStreetVendingDetail();
		RequestInfo requestInfo = vendingRequest.getRequestInfo();
		AuditDetails auditDetails = StreetVendingUtil.getAuditDetails(requestInfo.getUserInfo().getUuid(), true);

		streetVendingDetail.setApplicationId(applicationId);
		streetVendingDetail.setAuditDetails(auditDetails);
		streetVendingDetail.setApplicationDate(auditDetails.getCreatedTime());

		List<String> customIds = getIdList(requestInfo, streetVendingDetail.getTenantId(),
				config.getStreetVendingApplicationKey(), config.getStreetVendingApplicationFormat(), 1);

		log.info("Enriched application request application no :" + customIds.get(0));

		streetVendingDetail.setApplicationNo(customIds.get(0));

		// Updating id in documents
		streetVendingDetail.getDocumentDetails().forEach(document -> {
			document.setApplicationId(applicationId);
			document.setDocumentDetailId(StreetVendingUtil.getRandonUUID());
			document.setAuditDetails(auditDetails);
		});

		String vendorId = StreetVendingUtil.getRandonUUID();

		streetVendingDetail.getVendorDetail().forEach(vendorDetail -> {
			if (!vendorDetail.getRelationshipType().equals(VendorRelationshipType.VENDOR.toString())) {
				vendorDetail.setVendorId(vendorId);
				vendorDetail.setId(StreetVendingUtil.getRandonUUID());
			} else {
				vendorDetail.setId(vendorId);
			}
			vendorDetail.setApplicationId(applicationId);
			vendorDetail.setAuditDetails(auditDetails);
		});

		streetVendingDetail.getBankDetail().setId(StreetVendingUtil.getRandonUUID());
		streetVendingDetail.getBankDetail().setApplicationId(applicationId);
		streetVendingDetail.getBankDetail().setAuditDetails(auditDetails);
		
		
		// Updating id and status for vending operation details
		streetVendingDetail.getVendingOperationTimeDetails().forEach(timedetails -> {
			timedetails.setApplicationId(applicationId);
			timedetails.setId(StreetVendingUtil.getRandonUUID());
		});
		
		// Updating id for beneficiary scheme details
		if (streetVendingDetail.getBenificiaryOfSocialSchemes() != null) {
		    streetVendingDetail.getBenificiaryOfSocialSchemes().forEach(beneficiary -> {
		        beneficiary.setId(StreetVendingUtil.getRandonUUID());
		        beneficiary.setApplicationId(applicationId);
		    });
		}
		
		log.info("Enriched application request data :" + streetVendingDetail);

	}

	/**
	 * Returns a list of numbers generated from idgen
	 *
	 * @param requestInfo RequestInfo from the request
	 * @param tenantId    tenantId of the city
	 * @param idKey       code of the field defined in application properties for
	 *                    which ids are generated for
	 * @param idformat    format in which ids are to be generated
	 * @param count       Number of ids to be generated
	 * @return List of ids generated using idGen service
	 */
	private List<String> getIdList(RequestInfo requestInfo, String tenantId, String idKey, String idformat, int count) {
		List<IdResponse> idResponses = idGenRepository.getId(requestInfo, tenantId, idKey, idformat, count)
				.getIdResponses();

		if (CollectionUtils.isEmpty(idResponses))
			throw new CustomException("IDGEN_ERROR", "No ids returned from idgen Service");

		return idResponses.stream().map(IdResponse::getId).toList();
	}

	public void enrichStreetVendingApplicationUponUpdate(String applicationStatus, StreetVendingRequest vendingRequest) {
		StreetVendingDetail vendingDetail = vendingRequest.getStreetVendingDetail();
		vendingDetail.getAuditDetails().setLastModifiedBy(vendingRequest.getRequestInfo().getUserInfo().getUuid());
		vendingDetail.getAuditDetails().setLastModifiedTime(StreetVendingUtil.getCurrentTimestamp());
		vendingDetail.setApplicationStatus(applicationStatus);
		//set validityDateForPersisterDate based on validityDate
		vendingDetail.setValidityDateForPersisterDate(
				vendingDetail.getValidityDate() != null ? vendingDetail.getValidityDate().toString() : null
		);
		vendingDetail.setExpireFlag(false);
	}

	public void enrichCreateStreetVendingDraftApplicationRequest(StreetVendingRequest vendingRequest) {
		String draftId = StreetVendingUtil.getRandonUUID();
		log.info("Enriching create draft street vending application with draft id :" + draftId);
		StreetVendingDetail streetVendingDetail = vendingRequest.getStreetVendingDetail();
		RequestInfo requestInfo = vendingRequest.getRequestInfo();
		AuditDetails auditDetails = StreetVendingUtil.getAuditDetails(requestInfo.getUserInfo().getUuid(), true);

		streetVendingDetail.setDraftId(draftId);
		streetVendingDetail.setAuditDetails(auditDetails);
		
	}
	
	public void enrichUpdateStreetVendingDraftApplicationRequest(StreetVendingRequest vendingRequest) {
		StreetVendingDetail streetVendingDetail = vendingRequest.getStreetVendingDetail();
		log.info("Enriching update draft street vending application with draft id :" + streetVendingDetail.getDraftId());
		RequestInfo requestInfo = vendingRequest.getRequestInfo();
		AuditDetails auditDetails = StreetVendingUtil.getAuditDetails(requestInfo.getUserInfo().getUuid(), false);

		streetVendingDetail.setAuditDetails(auditDetails);
		
	}

	/**
	 * Batch-enriches primary vendor details and addresses from {@code egov-user}
	 * using {@code vendorUuid}, {@code permanentAddressId}, and {@code correspondenceAddressId}
	 * on {@link StreetVendingDetail}.
	 *
	 * @param applications list of street-vending applications to enrich
	 * @param requestInfo  standard UPYOG request metadata
	 */
	public void enrichApplicationsFromUserService(List<StreetVendingDetail> applications, RequestInfo requestInfo) {
		if (CollectionUtils.isEmpty(applications)) {
			return;
		}
		String tenantId = applications.get(0).getTenantId();
		Set<String> vendorUuids = applications.stream()
				.map(StreetVendingDetail::getVendorUuid)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toSet());

		Set<Long> addressIds = applications.stream()
				.flatMap(app -> Stream.of(app.getPermanentAddressId(), app.getCorrespondenceAddressId()))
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
						applyAdditionalInfoFallback(primaryVendor, app);
						app.getVendorDetail().add(0, primaryVendor);
					}
				}
			}

			List<AddressV2> enrichedAddresses = new ArrayList<>();
			if (app.getPermanentAddressId() != null) {
				AddressV2 perm = userAddressMapper.toSvAddress(
						addressesById.get(app.getPermanentAddressId()), app.getVendorUuid());
				if (perm != null) {
					enrichedAddresses.add(perm);
				}
			}
			if (app.getCorrespondenceAddressId() != null) {
				AddressV2 corr = userAddressMapper.toSvAddress(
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
	 * Populates any blank fields on {@code target} from {@code additionalInfo.primaryVendor}
	 * when {@code egov-user} profile fields are missing, and removes {@code primaryVendor}
	 * from {@code additionalInfo} so duplicate/encrypted PII is not exposed in the response.
	 *
	 * @param target enriched primary {@link VendorDetail}
	 * @param app    application whose {@code additionalInfo} is read and sanitized
	 */
	@SuppressWarnings("unchecked")
	private void applyAdditionalInfoFallback(VendorDetail target, StreetVendingDetail app) {
		if (target == null || app == null || !(app.getAdditionalInfo() instanceof Map)) {
			return;
		}
		Map<String, Object> additional = new LinkedHashMap<>((Map<String, Object>) app.getAdditionalInfo());
		Object pvObj = additional.get("primaryVendor");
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

		additional.remove("primaryVendor");
		app.setAdditionalInfo(additional.isEmpty() ? null : additional);
	}

}
