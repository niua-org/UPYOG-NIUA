package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UrbanPropertyDetail;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Coordinates persistence and batch search enrichment of member asset declarations
 * (properties, income, vehicles) inside {@code upyog-family-service}.
 */
@Service
@Slf4j
public class FamilyMemberAssetService {

    private final UserPropertyRepository propertyRepository;
    private final UserIncomeRepository incomeRepository;
    private final UserVehicleRepository vehicleRepository;
    private final AssetAuthorizationService assetAuthorizationService;
    private final IdGenRepository idGenRepository;
    private final UrbanPropertyService urbanPropertyService;
    private final UserClient userClient;

    @Autowired
    public FamilyMemberAssetService(UserPropertyRepository propertyRepository,
                                    UserIncomeRepository incomeRepository,
                                    UserVehicleRepository vehicleRepository,
                                    AssetAuthorizationService assetAuthorizationService,
                                    @Autowired(required = false) IdGenRepository idGenRepository,
                                    @Autowired(required = false) UrbanPropertyService urbanPropertyService,
                                    @Autowired(required = false) UserClient userClient) {
        this.propertyRepository = propertyRepository;
        this.incomeRepository = incomeRepository;
        this.vehicleRepository = vehicleRepository;
        this.assetAuthorizationService = assetAuthorizationService;
        this.idGenRepository = idGenRepository;
        this.urbanPropertyService = urbanPropertyService;
        this.userClient = userClient;
    }

    /**
     * Persists properties, income, and vehicles declared on family members into local asset tables.
     *
     * @param members     list of family members carrying declared assets
     * @param tenantId    family tenant identifier
     * @param requestInfo request context envelope
     */
    @Transactional
    public void persistMemberAssets(List<FamilyMember> members, String tenantId, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(members)) {
            return;
        }
        String actorUuid = (requestInfo != null && requestInfo.getUserInfo() != null
                && StringUtils.isNotBlank(requestInfo.getUserInfo().getUuid()))
                ? requestInfo.getUserInfo().getUuid().trim()
                : AssetConstants.SYSTEM_USER_UUID;

        for (FamilyMember member : members) {
            if (member == null || StringUtils.isBlank(member.getUserUuid())) {
                continue;
            }
            String userUuid = member.getUserUuid().trim();
            String effectiveTenant = StringUtils.isNotBlank(member.getTenantId()) ? member.getTenantId() : tenantId;

            persistProperties(member.getProperties(), userUuid, effectiveTenant, actorUuid, requestInfo);
            persistIncome(member.getIncome(), userUuid, effectiveTenant, actorUuid, requestInfo);
            persistVehicles(member.getVehicles(), userUuid, effectiveTenant, actorUuid, requestInfo);
        }
    }

    /**
     * Batch-fetches active properties, income, and vehicles for all members across {@code families}
     * and enriches each {@link FamilyMember} contract.
     *
     * @param families    family aggregates to enrich
     * @param requestInfo request context envelope
     */
    public void enrichFamilyMemberAssets(List<Family> families, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(families)) {
            return;
        }

        List<String> memberUuids = families.stream()
                .filter(f -> f.getMembers() != null)
                .flatMap(f -> f.getMembers().stream())
                .map(FamilyMember::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (memberUuids.isEmpty()) {
            return;
        }

        Map<String, List<UserProperty>> propsByUser = propertyRepository != null
                ? propertyRepository.findPropertiesByUserUuids(memberUuids, true)
                : new HashMap<>();
        if (propsByUser == null) {
            propsByUser = new HashMap<>();
        }

        Map<String, UserIncome> incomeByUser = incomeRepository != null
                ? incomeRepository.findActiveIncomesByUserUuids(memberUuids, true)
                : new HashMap<>();
        if (incomeByUser == null) {
            incomeByUser = new HashMap<>();
        }

        Map<String, List<UserVehicle>> vehiclesByUser = vehicleRepository != null
                ? vehicleRepository.findVehiclesByUserUuids(memberUuids, true)
                : new HashMap<>();
        if (vehiclesByUser == null) {
            vehiclesByUser = new HashMap<>();
        }

        Map<String, UserDocument> hydratedDocs = hydrateReferencedDocuments(
                propsByUser, incomeByUser, vehiclesByUser, families.get(0).getTenantId(), requestInfo);

        for (Family family : families) {
            if (family.getMembers() == null) {
                continue;
            }
            for (FamilyMember member : family.getMembers()) {
                if (member == null || StringUtils.isBlank(member.getUserUuid())) {
                    continue;
                }
                String uuid = member.getUserUuid();
                List<UserProperty> dbProps = propsByUser.get(uuid);
                if (!CollectionUtils.isEmpty(dbProps)) {
                    member.setProperties(dbProps.stream()
                            .map(p -> toContractProperty(p, hydratedDocs))
                            .collect(Collectors.toList()));
                }
                UserIncome dbIncome = incomeByUser.get(uuid);
                if (dbIncome != null) {
                    member.setIncome(toContractIncome(dbIncome, hydratedDocs));
                }
                List<UserVehicle> dbVehicles = vehiclesByUser.get(uuid);
                if (!CollectionUtils.isEmpty(dbVehicles)) {
                    member.setVehicles(dbVehicles.stream()
                            .map(v -> toContractVehicle(v, hydratedDocs))
                            .collect(Collectors.toList()));
                }
            }
        }
    }

    private void persistProperties(List<org.upyog.family.web.contract.UserProperty> contractProps,
                                   String userUuid, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(contractProps) || propertyRepository == null) {
            return;
        }
        for (org.upyog.family.web.contract.UserProperty cp : contractProps) {
            if (cp == null) {
                continue;
            }
            UserProperty prop = toDomainProperty(cp, userUuid, tenantId);
            boolean isNewUrbanLink = false;

            if (StringUtils.isBlank(prop.getId())) {
                if (prop.getUrbanPropertyDetail() != null
                        && StringUtils.isNotBlank(prop.getUrbanPropertyDetail().getUpyogPropertyId())) {
                    String existingId = propertyRepository.findUrbanPropertyId(
                            userUuid, prop.getUrbanPropertyDetail().getUpyogPropertyId());
                    if (existingId != null) {
                        prop.setId(existingId);
                    } else {
                        isNewUrbanLink = true;
                    }
                } else if (prop.getRuralPropertyDetail() != null
                        && StringUtils.isNotBlank(prop.getRuralPropertyDetail().getPropertyId())) {
                    String existingId = propertyRepository.findRuralPropertyIdByPropertyId(
                            userUuid, prop.getRuralPropertyDetail().getPropertyId());
                    if (existingId != null) {
                        prop.setId(existingId);
                    }
                } else if (prop.getRuralPropertyDetail() != null
                        && StringUtils.isNotBlank(prop.getRuralPropertyDetail().getSurveyNumber())) {
                    String existingId = propertyRepository.findRuralPropertyId(
                            userUuid, prop.getRuralPropertyDetail().getSurveyNumber());
                    if (existingId != null) {
                        prop.setId(existingId);
                    }
                }
                if (StringUtils.isBlank(prop.getId())) {
                    prop.setId(UUID.randomUUID().toString());
                }
            } else {
                String existingOwner = propertyRepository.findUserUuidByPropertyId(prop.getId());
                if (existingOwner != null && !existingOwner.equals(userUuid)) {
                    log.warn("[FAMILY-ASSET-SERVICE] Cross-user property access blocked for ID {}", prop.getId());
                    prop.setId(UUID.randomUUID().toString());
                    isNewUrbanLink = prop.getUrbanPropertyDetail() != null;
                }
            }

            prop.setUserUuid(userUuid);
            prop.setTenantId(StringUtils.isNotBlank(prop.getTenantId()) ? prop.getTenantId() : tenantId);
            if (StringUtils.isBlank(prop.getStatus())) {
                prop.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
            }
            prop.setCreatedBy(actorUuid);
            prop.setLastModifiedBy(actorUuid);

            if (assetAuthorizationService != null) {
                String docId = assetAuthorizationService.persistAssetDocument(
                        prop.getDocument(), userUuid, prop.getTenantId(),
                        AssetConstants.DOC_REF_TYPE_PROPERTY, prop.getId(), actorUuid, requestInfo);
                if (StringUtils.isNotBlank(docId)) {
                    prop.setDocumentId(docId);
                }
            }

            if (AssetConstants.LOCALITY_TYPE_URBAN.equalsIgnoreCase(prop.getLocalityType())
                    && prop.getUrbanPropertyDetail() != null) {
                UrbanPropertyDetail urban = prop.getUrbanPropertyDetail();
                if (isNewUrbanLink && StringUtils.isNotBlank(prop.getConsentToken()) && urbanPropertyService != null) {
                    boolean consumed = urbanPropertyService.consumeConsentToken(
                            urban.getUpyogPropertyId(), prop.getConsentToken(), actorUuid, prop.getTenantId());
                    if (!consumed) {
                        throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_CONSENT_TOKEN,
                                AssetConstants.MSG_INVALID_PROPERTY_CONSENT_TOKEN_PREFIX + urban.getUpyogPropertyId());
                    }
                }
                urban.setPropertyRecordId(prop.getId());
                urban.setUserUuid(userUuid);
                urban.setTenantId(prop.getTenantId());
                urban.setCreatedBy(actorUuid);
                urban.setLastModifiedBy(actorUuid);
            }

            if (AssetConstants.LOCALITY_TYPE_RURAL.equalsIgnoreCase(prop.getLocalityType())
                    && prop.getRuralPropertyDetail() != null) {
                RuralPropertyDetail rural = prop.getRuralPropertyDetail();
                if (StringUtils.isBlank(rural.getPropertyId()) && idGenRepository != null) {
                    try {
                        rural.setPropertyId(idGenRepository.generateRuralPropertyId(requestInfo, prop.getTenantId()));
                    } catch (Exception e) {
                        log.warn("[FAMILY-ASSET-SERVICE] Failed to generate rural property ID: {}", e.getMessage());
                    }
                }
                rural.setPropertyRecordId(prop.getId());
                rural.setUserUuid(userUuid);
                rural.setTenantId(prop.getTenantId());
                rural.setCreatedBy(actorUuid);
                rural.setLastModifiedBy(actorUuid);
            }

            if (!CollectionUtils.isEmpty(prop.getOwners())) {
                for (PropertyOwner owner : prop.getOwners()) {
                    if (owner == null) {
                        continue;
                    }
                    if (StringUtils.isBlank(owner.getId())) {
                        owner.setId(UUID.randomUUID().toString());
                    }
                    owner.setPropertyId(prop.getId());
                    owner.setTenantId(prop.getTenantId());
                    owner.setCreatedBy(actorUuid);
                    owner.setLastModifiedBy(actorUuid);
                }
            }

            propertyRepository.saveProperty(prop);
        }
    }

    private void persistIncome(UserIncomeDetail contractIncome,
                               String userUuid, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (contractIncome == null || incomeRepository == null) {
            return;
        }
        UserIncome income = toDomainIncome(contractIncome, userUuid, tenantId);
        if (StringUtils.isBlank(income.getId())) {
            String existingId = incomeRepository.findActiveIncomeIdByUserUuid(userUuid);
            income.setId(existingId != null ? existingId : UUID.randomUUID().toString());
        } else {
            String existingOwner = incomeRepository.findUserUuidByIncomeId(income.getId());
            if (existingOwner != null && !existingOwner.equals(userUuid)) {
                log.warn("[FAMILY-ASSET-SERVICE] Cross-user income access blocked for ID {}", income.getId());
                income.setId(UUID.randomUUID().toString());
            }
        }
        income.setUserUuid(userUuid);
        income.setTenantId(StringUtils.isNotBlank(income.getTenantId()) ? income.getTenantId() : tenantId);
        if (StringUtils.isBlank(income.getStatus())) {
            income.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        income.setCreatedBy(actorUuid);
        income.setLastModifiedBy(actorUuid);

        if (assetAuthorizationService != null) {
            String salaryDocId = assetAuthorizationService.persistAssetDocument(
                    income.getSalaryProofDocument(), userUuid, income.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_INCOME_SALARY, income.getId(), actorUuid, requestInfo);
            if (StringUtils.isNotBlank(salaryDocId)) {
                income.setSalaryProofDocId(salaryDocId);
            }
            String taxDocId = assetAuthorizationService.persistAssetDocument(
                    income.getTaxProofDocument(), userUuid, income.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_INCOME_TAX, income.getId(), actorUuid, requestInfo);
            if (StringUtils.isNotBlank(taxDocId)) {
                income.setTaxProofDocId(taxDocId);
            }
        }

        incomeRepository.saveIncome(income);
    }

    private void persistVehicles(List<UserVehicleDetail> contractVehicles,
                                 String userUuid, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(contractVehicles) || vehicleRepository == null) {
            return;
        }
        for (UserVehicleDetail cv : contractVehicles) {
            if (cv == null) {
                continue;
            }
            UserVehicle veh = toDomainVehicle(cv, userUuid, tenantId);
            if (StringUtils.isBlank(veh.getId())) {
                if (StringUtils.isNotBlank(veh.getVehicleNumber())) {
                    String existingId = vehicleRepository.findVehicleIdByUserAndNumber(userUuid, veh.getVehicleNumber());
                    if (existingId != null) {
                        veh.setId(existingId);
                    }
                }
                if (StringUtils.isBlank(veh.getId())) {
                    veh.setId(UUID.randomUUID().toString());
                }
            } else {
                String existingOwner = vehicleRepository.findUserUuidByVehicleId(veh.getId());
                if (existingOwner != null && !existingOwner.equals(userUuid)) {
                    log.warn("[FAMILY-ASSET-SERVICE] Cross-user vehicle access blocked for ID {}", veh.getId());
                    veh.setId(UUID.randomUUID().toString());
                }
            }
            veh.setUserUuid(userUuid);
            veh.setTenantId(StringUtils.isNotBlank(veh.getTenantId()) ? veh.getTenantId() : tenantId);
            if (StringUtils.isBlank(veh.getStatus())) {
                veh.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
            }
            veh.setCreatedBy(actorUuid);
            veh.setLastModifiedBy(actorUuid);

            if (assetAuthorizationService != null) {
                String rcDocId = assetAuthorizationService.persistAssetDocument(
                        veh.getRcDocument(), userUuid, veh.getTenantId(),
                        AssetConstants.DOC_REF_TYPE_VEHICLE_RC, veh.getId(), actorUuid, requestInfo);
                if (StringUtils.isNotBlank(rcDocId)) {
                    veh.setRcDocId(rcDocId);
                }
            }

            vehicleRepository.saveVehicle(veh);
        }
    }

    private Map<String, UserDocument> hydrateReferencedDocuments(Map<String, List<UserProperty>> propsByUser,
                                                                 Map<String, UserIncome> incomeByUser,
                                                                 Map<String, List<UserVehicle>> vehiclesByUser,
                                                                 String tenantId,
                                                                 RequestInfo requestInfo) {
        if (userClient == null) {
            return Collections.emptyMap();
        }
        List<String> docIds = new ArrayList<>();
        propsByUser.values().stream().flatMap(List::stream)
                .map(UserProperty::getDocumentId).filter(StringUtils::isNotBlank).forEach(docIds::add);
        for (UserIncome inc : incomeByUser.values()) {
            if (StringUtils.isNotBlank(inc.getSalaryProofDocId())) {
                docIds.add(inc.getSalaryProofDocId());
            }
            if (StringUtils.isNotBlank(inc.getTaxProofDocId())) {
                docIds.add(inc.getTaxProofDocId());
            }
        }
        vehiclesByUser.values().stream().flatMap(List::stream)
                .map(UserVehicle::getRcDocId).filter(StringUtils::isNotBlank).forEach(docIds::add);
        List<String> uniqueIds = docIds.stream().distinct().collect(Collectors.toList());
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userClient.searchDocumentsByIds(uniqueIds, tenantId, requestInfo);
    }

    private UserProperty toDomainProperty(org.upyog.family.web.contract.UserProperty cp, String userUuid, String tenantId) {
        String effectiveConsent = cp.getConsentToken();
        if (StringUtils.isBlank(effectiveConsent) && cp.getUrbanPropertyDetail() != null) {
            effectiveConsent = cp.getUrbanPropertyDetail().getConsentToken();
        }
        UrbanPropertyDetail urban = null;
        if (cp.getUrbanPropertyDetail() != null) {
            org.upyog.family.web.contract.UrbanPropertyDetail cu = cp.getUrbanPropertyDetail();
            urban = UrbanPropertyDetail.builder()
                    .id(cu.getId())
                    .propertyRecordId(cu.getPropertyId())
                    .tenantId(StringUtils.isNotBlank(cp.getTenantId()) ? cp.getTenantId() : tenantId)
                    .userUuid(userUuid)
                    .upyogPropertyId(cu.getUpyogPropertyId())
                    .propertyTaxAmount(cu.getPropertyTaxAmount())
                    .urbanAddress(cu.getUrbanAddress())
                    .build();
        }
        RuralPropertyDetail rural = null;
        if (cp.getRuralPropertyDetail() != null) {
            org.upyog.family.web.contract.RuralPropertyDetail cr = cp.getRuralPropertyDetail();
            rural = RuralPropertyDetail.builder()
                    .id(cr.getId())
                    .propertyRecordId(cr.getPropertyId())
                    .propertyId(StringUtils.isNotBlank(cr.getPropertyId()) ? cr.getPropertyId() : cp.getPropertyId())
                    .tenantId(StringUtils.isNotBlank(cp.getTenantId()) ? cp.getTenantId() : tenantId)
                    .userUuid(userUuid)
                    .gramPanchayat(cr.getGramPanchayat())
                    .villageName(cr.getVillageName())
                    .wardNumber(cr.getWardNumber())
                    .propertyAddress(cr.getPropertyAddress())
                    .propertyType(cr.getPropertyType())
                    .propertyUsage(cr.getPropertyUsage())
                    .surveyNumber(cr.getSurveyNumber())
                    .build();
        }
        List<PropertyOwner> owners = new ArrayList<>();
        if (cp.getOwners() != null) {
            for (org.upyog.family.web.contract.PropertyOwner co : cp.getOwners()) {
                if (co == null) {
                    continue;
                }
                owners.add(PropertyOwner.builder()
                        .id(co.getId())
                        .propertyId(co.getPropertyId())
                        .userUuid(co.getUserUuid())
                        .ownerType(co.getOwnerType())
                        .active(co.getActive())
                        .additionalDetails(co.getAdditionalDetails())
                        .build());
            }
        }
        return UserProperty.builder()
                .id(cp.getId())
                .userUuid(StringUtils.isNotBlank(cp.getUserUuid()) ? cp.getUserUuid() : userUuid)
                .tenantId(StringUtils.isNotBlank(cp.getTenantId()) ? cp.getTenantId() : tenantId)
                .localityType(cp.getLocalityType())
                .ownershipType(cp.getOwnershipType())
                .declarationConfirmed(cp.getDeclarationConfirmed())
                .consentToken(effectiveConsent)
                .document(cp.getDocument())
                .documentId(cp.getDocument() != null ? cp.getDocument().getId() : null)
                .urbanPropertyDetail(urban)
                .ruralPropertyDetail(rural)
                .owners(owners)
                .build();
    }

    private UserIncome toDomainIncome(UserIncomeDetail ci, String userUuid, String tenantId) {
        return UserIncome.builder()
                .id(ci.getId())
                .userUuid(StringUtils.isNotBlank(ci.getUserUuid()) ? ci.getUserUuid() : userUuid)
                .tenantId(StringUtils.isNotBlank(ci.getTenantId()) ? ci.getTenantId() : tenantId)
                .occupation(ci.getOccupation())
                .annualIncome(ci.getAnnualIncome())
                .identifierType(ci.getIdentifierType())
                .identifierValue(ci.getIdentifierValue())
                .isVerified(ci.getIsVerified())
                .verificationSource(ci.getVerificationSource())
                .otpVerified(ci.getOtpVerified())
                .salaryProofDocument(ci.getSalaryProofDocument())
                .salaryProofDocId(ci.getSalaryProofDocument() != null ? ci.getSalaryProofDocument().getId() : null)
                .taxProofDocument(ci.getTaxProofDocument())
                .taxProofDocId(ci.getTaxProofDocument() != null ? ci.getTaxProofDocument().getId() : null)
                .additionalDetails(ci.getAdditionalDetails())
                .build();
    }

    private UserVehicle toDomainVehicle(UserVehicleDetail cv, String userUuid, String tenantId) {
        return UserVehicle.builder()
                .id(cv.getId())
                .userUuid(StringUtils.isNotBlank(cv.getUserUuid()) ? cv.getUserUuid() : userUuid)
                .tenantId(StringUtils.isNotBlank(cv.getTenantId()) ? cv.getTenantId() : tenantId)
                .vehicleNumber(cv.getVehicleNumber())
                .purchaseDate(cv.getPurchaseDate())
                .isVerified(cv.getIsVerified())
                .validationSource(cv.getValidationSource())
                .vehicleType(cv.getVehicleType())
                .makerModel(cv.getMakerModel())
                .fuelType(cv.getFuelType())
                .category(cv.getCategory())
                .rcDocument(cv.getRcDocument())
                .rcDocId(cv.getRcDocument() != null ? cv.getRcDocument().getId() : null)
                .additionalDetails(cv.getAdditionalDetails())
                .build();
    }

    private org.upyog.family.web.contract.UserProperty toContractProperty(UserProperty p, Map<String, UserDocument> docs) {
        org.upyog.family.web.contract.UrbanPropertyDetail urban = null;
        if (p.getUrbanPropertyDetail() != null) {
            UrbanPropertyDetail du = p.getUrbanPropertyDetail();
            urban = org.upyog.family.web.contract.UrbanPropertyDetail.builder()
                    .id(du.getPropertyRecordId())
                    .propertyId(p.getId())
                    .upyogPropertyId(du.getUpyogPropertyId())
                    .propertyTaxAmount(du.getPropertyTaxAmount())
                    .urbanAddress(du.getUrbanAddress())
                    .build();
        }
        org.upyog.family.web.contract.RuralPropertyDetail rural = null;
        String businessPropertyId = null;
        if (p.getRuralPropertyDetail() != null) {
            RuralPropertyDetail dr = p.getRuralPropertyDetail();
            businessPropertyId = dr.getPropertyId();
            rural = org.upyog.family.web.contract.RuralPropertyDetail.builder()
                    .id(dr.getPropertyRecordId())
                    .propertyId(dr.getPropertyId())
                    .gramPanchayat(dr.getGramPanchayat())
                    .villageName(dr.getVillageName())
                    .wardNumber(dr.getWardNumber())
                    .propertyAddress(dr.getPropertyAddress())
                    .propertyType(dr.getPropertyType())
                    .propertyUsage(dr.getPropertyUsage())
                    .surveyNumber(dr.getSurveyNumber())
                    .build();
        }
        List<org.upyog.family.web.contract.PropertyOwner> owners = new ArrayList<>();
        if (p.getOwners() != null) {
            for (PropertyOwner o : p.getOwners()) {
                owners.add(org.upyog.family.web.contract.PropertyOwner.builder()
                        .id(o.getId())
                        .propertyId(o.getPropertyId())
                        .userUuid(o.getUserUuid())
                        .ownerType(o.getOwnerType())
                        .active(o.getActive())
                        .additionalDetails(o.getAdditionalDetails())
                        .auditDetails(AuditDetails.builder()
                                .createdBy(o.getCreatedBy())
                                .createdTime(o.getCreatedTime())
                                .lastModifiedBy(o.getLastModifiedBy())
                                .lastModifiedTime(o.getLastModifiedTime())
                                .build())
                        .build());
            }
        }
        UserDocument doc = resolveHydratedDoc(p.getDocumentId(), p.getDocument(), docs);
        return org.upyog.family.web.contract.UserProperty.builder()
                .id(p.getId())
                .propertyId(businessPropertyId != null ? businessPropertyId : p.getId())
                .userUuid(p.getUserUuid())
                .tenantId(p.getTenantId())
                .localityType(p.getLocalityType())
                .ownershipType(p.getOwnershipType())
                .declarationConfirmed(p.getDeclarationConfirmed())
                .urbanPropertyDetail(urban)
                .ruralPropertyDetail(rural)
                .owners(owners)
                .document(doc)
                .auditDetails(AuditDetails.builder()
                        .createdBy(p.getCreatedBy())
                        .createdTime(p.getCreatedTime())
                        .lastModifiedBy(p.getLastModifiedBy())
                        .lastModifiedTime(p.getLastModifiedTime())
                        .build())
                .build();
    }

    private UserIncomeDetail toContractIncome(UserIncome inc, Map<String, UserDocument> docs) {
        return UserIncomeDetail.builder()
                .id(inc.getId())
                .userUuid(inc.getUserUuid())
                .tenantId(inc.getTenantId())
                .occupation(inc.getOccupation())
                .annualIncome(inc.getAnnualIncome())
                .identifierType(inc.getIdentifierType())
                .identifierValue(inc.getIdentifierValue())
                .isVerified(inc.getIsVerified())
                .verificationSource(inc.getVerificationSource())
                .otpVerified(inc.getOtpVerified())
                .salaryProofDocument(resolveHydratedDoc(inc.getSalaryProofDocId(), inc.getSalaryProofDocument(), docs))
                .taxProofDocument(resolveHydratedDoc(inc.getTaxProofDocId(), inc.getTaxProofDocument(), docs))
                .additionalDetails(inc.getAdditionalDetails())
                .auditDetails(AuditDetails.builder()
                        .createdBy(inc.getCreatedBy())
                        .createdTime(inc.getCreatedTime())
                        .lastModifiedBy(inc.getLastModifiedBy())
                        .lastModifiedTime(inc.getLastModifiedTime())
                        .build())
                .build();
    }

    private UserVehicleDetail toContractVehicle(UserVehicle v, Map<String, UserDocument> docs) {
        return UserVehicleDetail.builder()
                .id(v.getId())
                .userUuid(v.getUserUuid())
                .tenantId(v.getTenantId())
                .vehicleNumber(v.getVehicleNumber())
                .purchaseDate(v.getPurchaseDate())
                .isVerified(v.getIsVerified())
                .validationSource(v.getValidationSource())
                .vehicleType(v.getVehicleType())
                .makerModel(v.getMakerModel())
                .fuelType(v.getFuelType())
                .category(v.getCategory())
                .rcDocument(resolveHydratedDoc(v.getRcDocId(), v.getRcDocument(), docs))
                .additionalDetails(v.getAdditionalDetails())
                .auditDetails(AuditDetails.builder()
                        .createdBy(v.getCreatedBy())
                        .createdTime(v.getCreatedTime())
                        .lastModifiedBy(v.getLastModifiedBy())
                        .lastModifiedTime(v.getLastModifiedTime())
                        .build())
                .build();
    }

    private UserDocument resolveHydratedDoc(String docId, UserDocument existingDoc, Map<String, UserDocument> docs) {
        if (StringUtils.isNotBlank(docId) && docs != null && docs.containsKey(docId)) {
            return docs.get(docId);
        }
        return existingDoc;
    }
}
