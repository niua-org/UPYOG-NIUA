package org.upyog.family.util;

import org.junit.jupiter.api.Test;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyDetailEnricherBranchCoverageTest {

  private final AuditDetails audit = AuditDetails.builder().createdBy("c").build();

  @Test
  void enrichFamilyAddressDetails_stampsIdsAndAudit() {
    FamilyAddressDetail addr = FamilyAddressDetail.builder().build();
    ArrayList<FamilyAddressDetail> addresses = new ArrayList<>();
    addresses.add(null);
    addresses.add(addr);
    Family family = Family.builder().addressDetails(addresses).build();
    FamilyDetailEnricher.enrichFamilyAddressDetails(null, "f1", audit);
    FamilyDetailEnricher.enrichFamilyAddressDetails(Family.builder().build(), "f1", audit);
    FamilyDetailEnricher.enrichFamilyAddressDetails(family, "f1", audit);
    assertEquals("f1", addr.getFamilyId());
    assertNotNull(addr.getId());
    assertEquals(audit, addr.getAuditDetails());
  }

  @Test
  void enrichMemberChildLists_coversAssetsDocumentsAndRelations() {
    FamilyMember member = FamilyMember.builder()
        .userUuid("u1")
        .voterIdDocFilestoreId("fs-voter")
        .divyangDocFilestoreId("fs-divyang")
        .properties(List.of(UserProperty.builder().build()))
        .incomes(List.of(UserIncomeDetail.builder().build()))
        .vehicles(List.of(UserVehicleDetail.builder().build()))
        .bankDetails(List.of(FamilyMemberBankDetail.builder().build()))
        .agricultureLandDetails(List.of(FamilyMemberAgricultureLandDetail.builder().build()))
        .educationalDetails(List.of(FamilyMemberEducationalDetail.builder().build()))
        .pobDetails(List.of(FamilyMemberPobDetail.builder().build()))
        .relationDetails(List.of(FamilyMemberRelationDetail.builder()
            .deathCertificateFilestoreId("fs-death")
            .relationType("FATHER")
            .build()))
        .documents(new ArrayList<>(List.of(FamilyDocument.builder().build())))
        .build();

    FamilyDetailEnricher.enrichMemberChildLists(null, "pg.citya", audit);
    FamilyDetailEnricher.enrichMemberChildLists(member, "pg.citya", audit);

    assertEquals("pg.citya", member.getProperties().get(0).getTenantId());
    assertEquals("u1", member.getIncomes().get(0).getUserUuid());
    assertFalse(member.getDocuments().isEmpty());
    long voterDocs = member.getDocuments().stream()
        .filter(d -> FamilyConstants.DOC_OWNER_VOTER_ID.equals(d.getOwnerType()))
        .count();
    assertEquals(1, voterDocs);

    FamilyDetailEnricher.enrichMemberChildLists(member, "pg.citya", audit);
    assertEquals(1, member.getDocuments().stream()
        .filter(d -> FamilyConstants.DOC_OWNER_VOTER_ID.equals(d.getOwnerType()))
        .count());
  }

  @Test
  void enrichDocument_setsDefaults() {
    FamilyDocument doc = FamilyDocument.builder().build();
    FamilyDetailEnricher.enrichDocument(null, "o1", FamilyConstants.DOC_OWNER_FAMILY_MEMBER, "t", audit);
    FamilyDetailEnricher.enrichDocument(doc, "o1", FamilyConstants.DOC_OWNER_FAMILY_MEMBER, "t", audit);
    assertEquals("o1", doc.getOwnerId());
    assertEquals(FamilyConstants.DOC_OWNER_FAMILY_MEMBER, doc.getOwnerType());
    assertTrue(doc.getActive());
    assertEquals(audit, doc.getAuditDetails());
    assertNotNull(doc.getId());
  }
}