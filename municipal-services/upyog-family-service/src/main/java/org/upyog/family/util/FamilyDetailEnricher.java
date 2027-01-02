package org.upyog.family.util;

import org.apache.commons.lang3.StringUtils;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberBankDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.UserVehicleDetail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Shared enrichment helpers for stamping identifiers, owning keys, and audit metadata
 * across household address details, member detail lists, assets, and generic documents.
 */
public final class FamilyDetailEnricher {

    private FamilyDetailEnricher() {
    }

    /**
     * Stamps primary keys, {@code familyId}, and {@link AuditDetails} on household address entries.
     *
     * @param family   parent household aggregate
     * @param familyId generated or existing family business identifier
     * @param audit    audit metadata to assign when missing
     */
    public static void enrichFamilyAddressDetails(Family family, String familyId, AuditDetails audit) {
        if (family == null || family.getAddressDetails() == null) {
            return;
        }
        for (FamilyAddressDetail addr : family.getAddressDetails()) {
            if (addr == null) {
                continue;
            }
            if (StringUtils.isBlank(addr.getId())) {
                addr.setId(UUID.randomUUID().toString());
            }
            addr.setFamilyId(familyId);
            if (addr.getAuditDetails() == null) {
                addr.setAuditDetails(audit);
            }
        }
    }

    /**
     * Stamps owning identifiers ({@code userUuid}, {@code memberId}, {@code tenantId}) and audit metadata
     * across member assets, member detail lists, and member-owned {@code ug_family_document} records.
     * Also synchronizes model-only proof fields ({@code voterIdDocFilestoreId}, {@code divyangDocFilestoreId},
     * {@code relationDetails[].deathCertificateFilestoreId}) into {@code member.documents}.
     *
     * @param member   family member contract to enrich
     * @param tenantId household tenant identifier
     * @param audit    audit metadata to assign when missing
     */
    public static void enrichMemberChildLists(FamilyMember member, String tenantId, AuditDetails audit) {
        if (member == null) {
            return;
        }
        String userUuid = member.getUserUuid();
        String memberId = StringUtils.isNotBlank(member.getMemberId()) ? member.getMemberId() : member.getId();
        enrichProperties(member.getProperties(), tenantId, userUuid, audit);
        enrichIncomes(member.getIncomes(), tenantId, userUuid, audit);
        enrichVehicles(member.getVehicles(), tenantId, userUuid, audit);
        enrichBankDetails(member.getBankDetails(), memberId, audit);
        enrichAgricultureLandDetails(member.getAgricultureLandDetails(), memberId, audit);
        enrichEducationalDetails(member.getEducationalDetails(), memberId, audit);
        enrichPobDetails(member.getPobDetails(), memberId, audit);
        enrichRelationDetails(member, memberId, audit);
        if (StringUtils.isNotBlank(member.getVoterIdDocFilestoreId())) {
            ensureMemberDocument(member, FamilyConstants.DOC_OWNER_VOTER_ID, member.getVoterIdDocFilestoreId(), null);
        }
        if (StringUtils.isNotBlank(member.getDivyangDocFilestoreId())) {
            ensureMemberDocument(member, FamilyConstants.DOC_OWNER_DIVYANG_CERT, member.getDivyangDocFilestoreId(), null);
        }
        enrichMemberDocuments(member.getDocuments(), memberId, tenantId, audit);
    }

    private static void enrichProperties(List<UserProperty> properties, String tenantId, String userUuid, AuditDetails audit) {
        if (properties == null) {
            return;
        }
        for (UserProperty prop : properties) {
            if (prop == null) {
                continue;
            }
            prop.setTenantId(tenantId);
            if (StringUtils.isBlank(prop.getUserUuid())) {
                prop.setUserUuid(userUuid);
            }
            if (prop.getAuditDetails() == null) {
                prop.setAuditDetails(audit);
            }
        }
    }

    private static void enrichIncomes(List<UserIncomeDetail> incomes, String tenantId, String userUuid, AuditDetails audit) {
        if (incomes == null) {
            return;
        }
        for (UserIncomeDetail inc : incomes) {
            if (inc == null) {
                continue;
            }
            inc.setTenantId(tenantId);
            if (StringUtils.isBlank(inc.getUserUuid())) {
                inc.setUserUuid(userUuid);
            }
            if (inc.getAuditDetails() == null) {
                inc.setAuditDetails(audit);
            }
        }
    }

    private static void enrichVehicles(List<UserVehicleDetail> vehicles, String tenantId, String userUuid, AuditDetails audit) {
        if (vehicles == null) {
            return;
        }
        for (UserVehicleDetail vehicle : vehicles) {
            if (vehicle == null) {
                continue;
            }
            vehicle.setTenantId(tenantId);
            if (StringUtils.isBlank(vehicle.getUserUuid())) {
                vehicle.setUserUuid(userUuid);
            }
            if (vehicle.getAuditDetails() == null) {
                vehicle.setAuditDetails(audit);
            }
        }
    }

    private static void enrichBankDetails(List<FamilyMemberBankDetail> details, String memberId, AuditDetails audit) {
        if (details == null) {
            return;
        }
        for (FamilyMemberBankDetail b : details) {
            if (b == null) {
                continue;
            }
            if (StringUtils.isBlank(b.getId())) {
                b.setId(UUID.randomUUID().toString());
            }
            b.setMemberId(memberId);
            if (b.getAuditDetails() == null) {
                b.setAuditDetails(audit);
            }
        }
    }

    private static void enrichAgricultureLandDetails(List<FamilyMemberAgricultureLandDetail> details, String memberId, AuditDetails audit) {
        if (details == null) {
            return;
        }
        for (FamilyMemberAgricultureLandDetail ag : details) {
            if (ag == null) {
                continue;
            }
            if (StringUtils.isBlank(ag.getId())) {
                ag.setId(UUID.randomUUID().toString());
            }
            ag.setMemberId(memberId);
            if (ag.getAuditDetails() == null) {
                ag.setAuditDetails(audit);
            }
        }
    }

    private static void enrichEducationalDetails(List<FamilyMemberEducationalDetail> details, String memberId, AuditDetails audit) {
        if (details == null) {
            return;
        }
        for (FamilyMemberEducationalDetail ed : details) {
            if (ed == null) {
                continue;
            }
            if (StringUtils.isBlank(ed.getId())) {
                ed.setId(UUID.randomUUID().toString());
            }
            ed.setMemberId(memberId);
            if (ed.getAuditDetails() == null) {
                ed.setAuditDetails(audit);
            }
        }
    }

    private static void enrichPobDetails(List<FamilyMemberPobDetail> details, String memberId, AuditDetails audit) {
        if (details == null) {
            return;
        }
        for (FamilyMemberPobDetail pob : details) {
            if (pob == null) {
                continue;
            }
            if (StringUtils.isBlank(pob.getId())) {
                pob.setId(UUID.randomUUID().toString());
            }
            pob.setMemberId(memberId);
            if (pob.getAuditDetails() == null) {
                pob.setAuditDetails(audit);
            }
        }
    }

    private static void enrichRelationDetails(FamilyMember member, String memberId, AuditDetails audit) {
        if (member.getRelationDetails() == null) {
            return;
        }
        for (FamilyMemberRelationDetail rel : member.getRelationDetails()) {
            if (rel == null) {
                continue;
            }
            if (StringUtils.isBlank(rel.getId())) {
                rel.setId(UUID.randomUUID().toString());
            }
            rel.setMemberId(memberId);
            if (rel.getAuditDetails() == null) {
                rel.setAuditDetails(audit);
            }
            if (StringUtils.isNotBlank(rel.getDeathCertificateFilestoreId())) {
                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put(FamilyConstants.META_KEY_RELATION_ID, rel.getId());
                meta.put(FamilyConstants.META_KEY_RELATION_TYPE, rel.getRelationType());
                ensureMemberDocument(member, FamilyConstants.DOC_OWNER_DEATH_CERT,
                        rel.getDeathCertificateFilestoreId(), meta);
            }
        }
    }

    private static void enrichMemberDocuments(List<FamilyDocument> memberDocs, String memberId, String tenantId, AuditDetails audit) {
        if (memberDocs == null) {
            return;
        }
        for (FamilyDocument doc : memberDocs) {
            enrichDocument(doc, memberId, FamilyConstants.DOC_OWNER_FAMILY_MEMBER, tenantId, audit);
        }
    }

    /**
     * Stamps primary key, owning key, owner type, tenant, active flag, and audit metadata on a {@link FamilyDocument}.
     *
     * @param doc              document contract to enrich
     * @param ownerId          family business ID or member ID owning this document
     * @param defaultOwnerType fallback owner type when not explicitly supplied
     * @param tenantId         tenant identifier
     * @param audit            audit metadata to assign when missing
     */
    public static void enrichDocument(FamilyDocument doc,
                                      String ownerId,
                                      String defaultOwnerType,
                                      String tenantId,
                                      AuditDetails audit) {
        if (doc == null) {
            return;
        }
        if (StringUtils.isBlank(doc.getId())) {
            doc.setId(UUID.randomUUID().toString());
        }
        doc.setOwnerId(ownerId);
        if (StringUtils.isBlank(doc.getOwnerType())) {
            doc.setOwnerType(defaultOwnerType);
        }
        doc.setTenantId(tenantId);
        if (doc.getActive() == null) {
            doc.setActive(true);
        }
        if (doc.getAuditDetails() == null) {
            doc.setAuditDetails(audit);
        }
    }

    private static void ensureMemberDocument(FamilyMember member,
                                             String ownerType,
                                             String filestoreId,
                                             Object additionalDetails) {
        if (member.getDocuments() == null) {
            member.setDocuments(new ArrayList<>());
        }
        for (FamilyDocument existing : member.getDocuments()) {
            if (existing != null
                    && ownerType.equalsIgnoreCase(existing.getOwnerType())
                    && filestoreId.equals(existing.getFilestoreId())) {
                return;
            }
        }
        member.getDocuments().add(FamilyDocument.builder()
                .ownerType(ownerType)
                .documentType(ownerType)
                .filestoreId(filestoreId)
                .active(true)
                .additionalDetails(additionalDetails)
                .build());
    }
}
