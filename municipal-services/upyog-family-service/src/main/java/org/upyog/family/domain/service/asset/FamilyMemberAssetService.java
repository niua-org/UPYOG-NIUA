package org.upyog.family.domain.service.asset;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.upyog.family.persistence.repository.FamilyMemberDetailRepository;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberBankDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Coordinates persistence and batch search enrichment of member asset declarations
 * (properties, income, vehicles) and structured member detail collections inside {@code upyog-family-service}.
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
    private final FamilyMemberDetailRepository memberDetailRepository;

    /**
     * Constructs {@link FamilyMemberAssetService} with mandatory asset repositories, services, and detail repository.
     *
     * @param propertyRepository        repository for citizen properties
     * @param incomeRepository          repository for citizen incomes
     * @param vehicleRepository         repository for citizen vehicles
     * @param assetAuthorizationService asset authorization service
     * @param idGenRepository           ID generator repository
     * @param urbanPropertyService      urban property consent service
     * @param memberDetailRepository    read-only repository for member detail collections
     */
    @Autowired
    public FamilyMemberAssetService(UserPropertyRepository propertyRepository,
                                    UserIncomeRepository incomeRepository,
                                    UserVehicleRepository vehicleRepository,
                                    AssetAuthorizationService assetAuthorizationService,
                                    IdGenRepository idGenRepository,
                                    UrbanPropertyService urbanPropertyService,
                                    FamilyMemberDetailRepository memberDetailRepository) {
        this.propertyRepository = Objects.requireNonNull(propertyRepository, "propertyRepository must not be null");
        this.incomeRepository = Objects.requireNonNull(incomeRepository, "incomeRepository must not be null");
        this.vehicleRepository = Objects.requireNonNull(vehicleRepository, "vehicleRepository must not be null");
        this.assetAuthorizationService = Objects.requireNonNull(assetAuthorizationService, "assetAuthorizationService must not be null");
        this.idGenRepository = Objects.requireNonNull(idGenRepository, "idGenRepository must not be null");
        this.urbanPropertyService = Objects.requireNonNull(urbanPropertyService, "urbanPropertyService must not be null");
        this.memberDetailRepository = Objects.requireNonNull(memberDetailRepository, "memberDetailRepository must not be null");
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
        String actorUuid = resolvePersistActorUuid(requestInfo);
        for (FamilyMember member : members) {
            persistAssetsForMember(member, tenantId, actorUuid, requestInfo);
        }
    }

    private String resolvePersistActorUuid(RequestInfo requestInfo) {
        if (requestInfo != null && requestInfo.getUserInfo() != null
                && StringUtils.isNotBlank(requestInfo.getUserInfo().getUuid())) {
            return requestInfo.getUserInfo().getUuid().trim();
        }
        return AssetConstants.SYSTEM_USER_UUID;
    }

    private void persistAssetsForMember(FamilyMember member, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (member == null || StringUtils.isBlank(member.getUserUuid())) {
            return;
        }
        String userUuid = member.getUserUuid().trim();
        String effectiveTenant = StringUtils.isNotBlank(member.getTenantId()) ? member.getTenantId() : tenantId;
        persistProperties(member.getProperties(), userUuid, effectiveTenant, actorUuid, requestInfo);
        persistIncomes(member.getIncomes(), userUuid, effectiveTenant, actorUuid, requestInfo);
        persistVehicles(member.getVehicles(), userUuid, effectiveTenant, actorUuid, requestInfo);
    }

    /**
     * Batch-fetches active properties, incomes, vehicles, and citizen detail lists for all members across {@code families}
     * and enriches each {@link FamilyMember} contract in a single pass.
     *
     * @param families    family aggregates to enrich
     * @param requestInfo request context envelope
     */
    public void enrichFamilyMemberAssets(List<Family> families, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(families)) {
            return;
        }

        boolean hasMembers = families.stream()
                .anyMatch(f -> f != null && !CollectionUtils.isEmpty(f.getMembers()));
        if (!hasMembers) {
            return;
        }

        List<String> memberUuids = families.stream()
                .filter(f -> f != null && f.getMembers() != null)
                .flatMap(f -> f.getMembers().stream())
                .map(FamilyMember::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        List<String> memberIds = families.stream()
                .filter(f -> f != null && f.getMembers() != null)
                .flatMap(f -> f.getMembers().stream())
                .map(this::resolveMemberKey)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (memberIds.isEmpty()) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_MEMBER_ID_REQUIRED_FOR_HYDRATION);
        }

        Map<String, List<UserProperty>> propsByUser = safeMap(!memberUuids.isEmpty()
                ? propertyRepository.findPropertiesByUserUuids(memberUuids, true)
                : null);

        Map<String, List<UserIncome>> incomesByUser = safeMap(!memberUuids.isEmpty()
                ? incomeRepository.findActiveIncomeListsByUserUuids(memberUuids, true)
                : null);

        Map<String, List<UserVehicle>> vehiclesByUser = safeMap(!memberUuids.isEmpty()
                ? vehicleRepository.findVehiclesByUserUuids(memberUuids, true)
                : null);

        Map<String, List<FamilyMemberBankDetail>> banksByMember = safeMap(
                memberDetailRepository.findBankDetailsByMemberIds(memberIds));
        Map<String, List<FamilyMemberAgricultureLandDetail>> agriByMember = safeMap(
                memberDetailRepository.findAgricultureLandDetailsByMemberIds(memberIds));
        Map<String, List<FamilyMemberEducationalDetail>> eduByMember = safeMap(
                memberDetailRepository.findEducationalDetailsByMemberIds(memberIds));
        Map<String, List<FamilyMemberPobDetail>> pobByMember = safeMap(
                memberDetailRepository.findPobDetailsByMemberIds(memberIds));
        Map<String, List<FamilyMemberRelationDetail>> relationsByMember = safeMap(
                memberDetailRepository.findRelationDetailsByMemberIds(memberIds));

        Map<String, UserDocument> hydratedDocs = hydrateReferencedDocuments(propsByUser, incomesByUser, vehiclesByUser);
        hydrateAllFamilyMembers(families, propsByUser, incomesByUser, vehiclesByUser,
                banksByMember, agriByMember, eduByMember, pobByMember, relationsByMember, hydratedDocs);
    }

    private void hydrateAllFamilyMembers(List<Family> families,
                                         Map<String, List<UserProperty>> propsByUser,
                                         Map<String, List<UserIncome>> incomesByUser,
                                         Map<String, List<UserVehicle>> vehiclesByUser,
                                         Map<String, List<FamilyMemberBankDetail>> banksByMember,
                                         Map<String, List<FamilyMemberAgricultureLandDetail>> agriByMember,
                                         Map<String, List<FamilyMemberEducationalDetail>> eduByMember,
                                         Map<String, List<FamilyMemberPobDetail>> pobByMember,
                                         Map<String, List<FamilyMemberRelationDetail>> relationsByMember,
                                         Map<String, UserDocument> hydratedDocs) {
        for (FamilyMember member : collectMembers(families)) {
            hydrateSingleMemberAssets(member, propsByUser, incomesByUser, vehiclesByUser,
                    banksByMember, agriByMember, eduByMember, pobByMember, relationsByMember, hydratedDocs);
        }
    }

    private List<FamilyMember> collectMembers(List<Family> families) {
        List<FamilyMember> members = new ArrayList<>();
        for (Family family : families) {
            if (family != null && family.getMembers() != null) {
                members.addAll(family.getMembers());
            }
        }
        return members;
    }

    private void hydrateSingleMemberAssets(FamilyMember member,
                                           Map<String, List<UserProperty>> propsByUser,
                                           Map<String, List<UserIncome>> incomesByUser,
                                           Map<String, List<UserVehicle>> vehiclesByUser,
                                           Map<String, List<FamilyMemberBankDetail>> banksByMember,
                                           Map<String, List<FamilyMemberAgricultureLandDetail>> agriByMember,
                                           Map<String, List<FamilyMemberEducationalDetail>> eduByMember,
                                           Map<String, List<FamilyMemberPobDetail>> pobByMember,
                                           Map<String, List<FamilyMemberRelationDetail>> relationsByMember,
                                           Map<String, UserDocument> hydratedDocs) {
        if (member == null) {
            return;
        }
        String uuid = member.getUserUuid();
        if (StringUtils.isNotBlank(uuid)) {
            assignAssetLists(member, propsByUser.get(uuid), incomesByUser.get(uuid), vehiclesByUser.get(uuid), hydratedDocs);
        }
        String memberKey = resolveMemberKey(member);
        if (StringUtils.isNotBlank(memberKey)) {
            assignDetailLists(member, memberKey, banksByMember, agriByMember, eduByMember, pobByMember, relationsByMember);
        }
        hydrateRelationDeathCertFilestoreIds(member);
    }

    private void assignAssetLists(FamilyMember member, List<UserProperty> dbProps, List<UserIncome> dbIncomes,
                                  List<UserVehicle> dbVehicles, Map<String, UserDocument> hydratedDocs) {
        if (!CollectionUtils.isEmpty(dbProps)) {
            member.setProperties(dbProps.stream().map(p -> toContractProperty(p, hydratedDocs)).toList());
        }
        if (!CollectionUtils.isEmpty(dbIncomes)) {
            member.setIncomes(dbIncomes.stream().map(inc -> toContractIncome(inc, hydratedDocs)).toList());
        }
        if (!CollectionUtils.isEmpty(dbVehicles)) {
            member.setVehicles(dbVehicles.stream().map(v -> toContractVehicle(v, hydratedDocs)).toList());
        }
    }

    private void assignDetailLists(FamilyMember member, String memberKey,
                                   Map<String, List<FamilyMemberBankDetail>> banksByMember,
                                   Map<String, List<FamilyMemberAgricultureLandDetail>> agriByMember,
                                   Map<String, List<FamilyMemberEducationalDetail>> eduByMember,
                                   Map<String, List<FamilyMemberPobDetail>> pobByMember,
                                   Map<String, List<FamilyMemberRelationDetail>> relationsByMember) {
        if (!CollectionUtils.isEmpty(banksByMember.get(memberKey))) {
            member.setBankDetails(banksByMember.get(memberKey));
        }
        if (!CollectionUtils.isEmpty(agriByMember.get(memberKey))) {
            member.setAgricultureLandDetails(agriByMember.get(memberKey));
        }
        if (!CollectionUtils.isEmpty(eduByMember.get(memberKey))) {
            member.setEducationalDetails(eduByMember.get(memberKey));
        }
        if (!CollectionUtils.isEmpty(pobByMember.get(memberKey))) {
            member.setPobDetails(pobByMember.get(memberKey));
        }
        if (!CollectionUtils.isEmpty(relationsByMember.get(memberKey))) {
            member.setRelationDetails(relationsByMember.get(memberKey));
        }
    }

    private String resolveMemberKey(FamilyMember member) {
        if (member == null) {
            return null;
        }
        return StringUtils.isNotBlank(member.getMemberId()) ? member.getMemberId() : member.getId();
    }

    private void hydrateRelationDeathCertFilestoreIds(FamilyMember member) {
        if (member == null || CollectionUtils.isEmpty(member.getRelationDetails())
                || CollectionUtils.isEmpty(member.getDocuments())) {
            return;
        }
        List<FamilyDocument> deathDocs = member.getDocuments().stream()
                .filter(d -> d != null && FamilyConstants.DOC_OWNER_DEATH_CERT.equalsIgnoreCase(d.getOwnerType())
                        && StringUtils.isNotBlank(d.getFilestoreId()))
                .toList();
        if (deathDocs.isEmpty()) {
            return;
        }
        for (FamilyMemberRelationDetail rel : member.getRelationDetails()) {
            assignDeathCertificateIfMissing(rel, deathDocs);
        }
    }

    private void assignDeathCertificateIfMissing(FamilyMemberRelationDetail rel, List<FamilyDocument> deathDocs) {
        if (rel == null || StringUtils.isNotBlank(rel.getDeathCertificateFilestoreId())) {
            return;
        }
        for (FamilyDocument doc : deathDocs) {
            if (matchesRelationDeathDoc(rel, doc)) {
                rel.setDeathCertificateFilestoreId(doc.getFilestoreId());
                return;
            }
        }
    }

    private boolean matchesRelationDeathDoc(FamilyMemberRelationDetail rel, FamilyDocument doc) {
        String relId = extractMetaField(doc.getAdditionalDetails(), FamilyConstants.META_KEY_RELATION_ID);
        String relType = extractMetaField(doc.getAdditionalDetails(), FamilyConstants.META_KEY_RELATION_TYPE);
        boolean idMatch = StringUtils.isNotBlank(relId) && relId.equals(rel.getId());
        boolean typeMatch = StringUtils.isNotBlank(relType) && relType.equalsIgnoreCase(rel.getRelationType());
        return idMatch || typeMatch || (relId == null && relType == null && Boolean.FALSE.equals(rel.getIsAlive()));
    }

    private String extractMetaField(Object additionalDetails, String key) {
        if (additionalDetails == null) {
            return null;
        }
        if (additionalDetails instanceof Map<?, ?> map) {
            Object val = map.get(key);
            return val != null ? String.valueOf(val) : null;
        }
        if (additionalDetails instanceof JsonNode node && node.hasNonNull(key)) {
            return node.get(key).asText();
        }
        return null;
    }

    private <T> Map<String, List<T>> safeMap(Map<String, List<T>> input) {
        return input != null ? input : new HashMap<>();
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
            boolean isNewUrbanLink = resolvePersistedPropertyId(prop, userUuid);
            stampPropertyAudit(prop, userUuid, tenantId, actorUuid);
            persistPropertyDocument(prop, userUuid, actorUuid, requestInfo);
            applyUrbanPropertyLink(prop, isNewUrbanLink, userUuid, actorUuid);
            applyRuralPropertyLink(prop, userUuid, actorUuid, requestInfo);
            stampPropertyOwners(prop, actorUuid);
            propertyRepository.saveProperty(prop);
        }
    }

    private boolean resolvePersistedPropertyId(UserProperty prop, String userUuid) {
        boolean isNewUrbanLink = false;
        if (StringUtils.isBlank(prop.getId())) {
            isNewUrbanLink = assignExistingPropertyId(prop, userUuid);
            if (StringUtils.isBlank(prop.getId())) {
                prop.setId(UUID.randomUUID().toString());
            }
            return isNewUrbanLink;
        }
        String existingOwner = propertyRepository.findUserUuidByPropertyId(prop.getId());
        if (existingOwner != null && !existingOwner.equals(userUuid)) {
            log.warn("[FAMILY-ASSET-SERVICE] Cross-user property access blocked for ID {}", prop.getId());
            prop.setId(UUID.randomUUID().toString());
            return prop.getUrbanPropertyDetail() != null;
        }
        return false;
    }

    private boolean assignExistingPropertyId(UserProperty prop, String userUuid) {
        if (prop.getUrbanPropertyDetail() != null
                && StringUtils.isNotBlank(prop.getUrbanPropertyDetail().getUpyogPropertyId())) {
            String existingId = propertyRepository.findUrbanPropertyId(
                    userUuid, prop.getUrbanPropertyDetail().getUpyogPropertyId());
            if (existingId != null) {
                prop.setId(existingId);
                return false;
            }
            return true;
        }
        if (prop.getRuralPropertyDetail() != null
                && StringUtils.isNotBlank(prop.getRuralPropertyDetail().getPropertyId())) {
            String existingId = propertyRepository.findRuralPropertyIdByPropertyId(
                    userUuid, prop.getRuralPropertyDetail().getPropertyId());
            if (existingId != null) {
                prop.setId(existingId);
            }
            return false;
        }
        if (prop.getRuralPropertyDetail() != null
                && StringUtils.isNotBlank(prop.getRuralPropertyDetail().getSurveyNumber())) {
            String existingId = propertyRepository.findRuralPropertyId(
                    userUuid, prop.getRuralPropertyDetail().getSurveyNumber());
            if (existingId != null) {
                prop.setId(existingId);
            }
        }
        return false;
    }

    private void stampPropertyAudit(UserProperty prop, String userUuid, String tenantId, String actorUuid) {
        prop.setUserUuid(userUuid);
        prop.setTenantId(StringUtils.isNotBlank(prop.getTenantId()) ? prop.getTenantId() : tenantId);
        if (StringUtils.isBlank(prop.getStatus())) {
            prop.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        prop.setCreatedBy(actorUuid);
        prop.setLastModifiedBy(actorUuid);
    }

    private void persistPropertyDocument(UserProperty prop, String userUuid, String actorUuid, RequestInfo requestInfo) {
        if (assetAuthorizationService == null) {
            return;
        }
        String docId = assetAuthorizationService.persistAssetDocument(
                prop.getDocument(), userUuid, prop.getTenantId(),
                AssetConstants.DOC_REF_TYPE_PROPERTY, prop.getId(), actorUuid, requestInfo);
        if (StringUtils.isNotBlank(docId)) {
            prop.setDocumentId(docId);
        }
    }

    private void applyUrbanPropertyLink(UserProperty prop, boolean isNewUrbanLink, String userUuid, String actorUuid) {
        if (!AssetConstants.LOCALITY_TYPE_URBAN.equalsIgnoreCase(prop.getLocalityType())
                || prop.getUrbanPropertyDetail() == null) {
            return;
        }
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

    private void applyRuralPropertyLink(UserProperty prop, String userUuid, String actorUuid, RequestInfo requestInfo) {
        if (!AssetConstants.LOCALITY_TYPE_RURAL.equalsIgnoreCase(prop.getLocalityType())
                || prop.getRuralPropertyDetail() == null) {
            return;
        }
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

    private void stampPropertyOwners(UserProperty prop, String actorUuid) {
        if (CollectionUtils.isEmpty(prop.getOwners())) {
            return;
        }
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

    private void persistIncomes(List<UserIncomeDetail> contractIncomes,
                                String userUuid, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(contractIncomes) || incomeRepository == null) {
            return;
        }
        for (UserIncomeDetail contractIncome : contractIncomes) {
            persistOneIncome(contractIncome, userUuid, tenantId, actorUuid, requestInfo);
        }
    }

    private void persistVehicles(List<UserVehicleDetail> contractVehicles,
                                 String userUuid, String tenantId, String actorUuid, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(contractVehicles) || vehicleRepository == null) {
            return;
        }
        for (UserVehicleDetail cv : contractVehicles) {
            persistOneVehicle(cv, userUuid, tenantId, actorUuid, requestInfo);
        }
    }

    private void persistOneIncome(UserIncomeDetail contractIncome, String userUuid, String tenantId,
                                  String actorUuid, RequestInfo requestInfo) {
        if (contractIncome == null) {
            return;
        }
        UserIncome income = toDomainIncome(contractIncome, userUuid, tenantId);
        resolveIncomeId(income, userUuid);
        income.setUserUuid(userUuid);
        income.setTenantId(StringUtils.isNotBlank(income.getTenantId()) ? income.getTenantId() : tenantId);
        if (StringUtils.isBlank(income.getStatus())) {
            income.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        income.setCreatedBy(actorUuid);
        income.setLastModifiedBy(actorUuid);
        persistIncomeDocuments(income, userUuid, actorUuid, requestInfo);
        incomeRepository.saveIncome(income);
    }

    private void persistOneVehicle(UserVehicleDetail cv, String userUuid, String tenantId,
                                   String actorUuid, RequestInfo requestInfo) {
        if (cv == null) {
            return;
        }
        UserVehicle veh = toDomainVehicle(cv, userUuid, tenantId);
        resolveVehicleId(veh, userUuid);
        veh.setUserUuid(userUuid);
        veh.setTenantId(StringUtils.isNotBlank(veh.getTenantId()) ? veh.getTenantId() : tenantId);
        if (StringUtils.isBlank(veh.getStatus())) {
            veh.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        veh.setCreatedBy(actorUuid);
        veh.setLastModifiedBy(actorUuid);
        persistVehicleDocument(veh, userUuid, actorUuid, requestInfo);
        vehicleRepository.saveVehicle(veh);
    }

    private void resolveIncomeId(UserIncome income, String userUuid) {
        if (StringUtils.isBlank(income.getId())) {
            income.setId(UUID.randomUUID().toString());
            return;
        }
        String existingOwner = incomeRepository.findUserUuidByIncomeId(income.getId());
        if (existingOwner != null && !existingOwner.equals(userUuid)) {
            log.warn("[FAMILY-ASSET-SERVICE] Cross-user income access blocked for ID {}", income.getId());
            income.setId(UUID.randomUUID().toString());
        }
    }

    private void persistIncomeDocuments(UserIncome income, String userUuid, String actorUuid, RequestInfo requestInfo) {
        if (assetAuthorizationService == null) {
            return;
        }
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

    private void resolveVehicleId(UserVehicle veh, String userUuid) {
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
            return;
        }
        String existingOwner = vehicleRepository.findUserUuidByVehicleId(veh.getId());
        if (existingOwner != null && !existingOwner.equals(userUuid)) {
            log.warn("[FAMILY-ASSET-SERVICE] Cross-user vehicle access blocked for ID {}", veh.getId());
            veh.setId(UUID.randomUUID().toString());
        }
    }

    private void persistVehicleDocument(UserVehicle veh, String userUuid, String actorUuid, RequestInfo requestInfo) {
        if (assetAuthorizationService == null) {
            return;
        }
        String rcDocId = assetAuthorizationService.persistAssetDocument(
                veh.getRcDocument(), userUuid, veh.getTenantId(),
                AssetConstants.DOC_REF_TYPE_VEHICLE_RC, veh.getId(), actorUuid, requestInfo);
        if (StringUtils.isNotBlank(rcDocId)) {
            veh.setRcDocId(rcDocId);
        }
    }

    private Map<String, UserDocument> hydrateReferencedDocuments(Map<String, List<UserProperty>> propsByUser,
                                                                 Map<String, List<UserIncome>> incomesByUser,
                                                                 Map<String, List<UserVehicle>> vehiclesByUser) {
        if (assetAuthorizationService == null) {
            return Collections.emptyMap();
        }
        List<String> docIds = new ArrayList<>();
        propsByUser.values().stream().flatMap(List::stream)
                .map(UserProperty::getDocumentId).filter(StringUtils::isNotBlank).forEach(docIds::add);
        incomesByUser.values().stream().flatMap(List::stream).forEach(inc -> {
            if (StringUtils.isNotBlank(inc.getSalaryProofDocId())) {
                docIds.add(inc.getSalaryProofDocId());
            }
            if (StringUtils.isNotBlank(inc.getTaxProofDocId())) {
                docIds.add(inc.getTaxProofDocId());
            }
        });
        vehiclesByUser.values().stream().flatMap(List::stream)
                .map(UserVehicle::getRcDocId).filter(StringUtils::isNotBlank).forEach(docIds::add);
        List<String> uniqueIds = docIds.stream().distinct().toList();
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return assetAuthorizationService.searchAssetDocumentsByIds(uniqueIds);
    }

    private UserProperty toDomainProperty(org.upyog.family.web.contract.UserProperty cp, String userUuid, String tenantId) {
        String effectiveConsent = cp.getConsentToken();
        if (StringUtils.isBlank(effectiveConsent) && cp.getUrbanPropertyDetail() != null) {
            effectiveConsent = cp.getUrbanPropertyDetail().getConsentToken();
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
                .urbanPropertyDetail(toDomainUrbanDetail(cp, userUuid, tenantId))
                .ruralPropertyDetail(toDomainRuralDetail(cp, userUuid, tenantId))
                .owners(toDomainOwners(cp))
                .build();
    }

    private UrbanPropertyDetail toDomainUrbanDetail(org.upyog.family.web.contract.UserProperty cp, String userUuid, String tenantId) {
        if (cp.getUrbanPropertyDetail() == null) {
            return null;
        }
        org.upyog.family.web.contract.UrbanPropertyDetail cu = cp.getUrbanPropertyDetail();
        return UrbanPropertyDetail.builder()
                .id(cu.getId())
                .propertyRecordId(cu.getPropertyId())
                .tenantId(StringUtils.isNotBlank(cp.getTenantId()) ? cp.getTenantId() : tenantId)
                .userUuid(userUuid)
                .upyogPropertyId(cu.getUpyogPropertyId())
                .propertyTaxAmount(cu.getPropertyTaxAmount())
                .urbanAddress(cu.getUrbanAddress())
                .build();
    }

    private RuralPropertyDetail toDomainRuralDetail(org.upyog.family.web.contract.UserProperty cp, String userUuid, String tenantId) {
        if (cp.getRuralPropertyDetail() == null) {
            return null;
        }
        org.upyog.family.web.contract.RuralPropertyDetail cr = cp.getRuralPropertyDetail();
        return RuralPropertyDetail.builder()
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

    private List<PropertyOwner> toDomainOwners(org.upyog.family.web.contract.UserProperty cp) {
        List<PropertyOwner> owners = new ArrayList<>();
        if (cp.getOwners() == null) {
            return owners;
        }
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
        return owners;
    }

    private UserIncome toDomainIncome(UserIncomeDetail ci, String userUuid, String tenantId) {
        return UserIncome.builder()
                .id(ci.getId())
                .userUuid(StringUtils.isNotBlank(ci.getUserUuid()) ? ci.getUserUuid() : userUuid)
                .tenantId(StringUtils.isNotBlank(ci.getTenantId()) ? ci.getTenantId() : tenantId)
                .sourceOfIncome(ci.getSourceOfIncome())
                .hasPanCard(ci.getHasPanCard())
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
                .sourceOfIncome(inc.getSourceOfIncome())
                .hasPanCard(inc.getHasPanCard())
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
