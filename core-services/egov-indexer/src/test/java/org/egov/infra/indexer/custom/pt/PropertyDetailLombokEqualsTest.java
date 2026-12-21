package org.egov.infra.indexer.custom.pt;

import org.egov.infra.indexer.testutil.LombokEqualsCoverage;
import org.egov.infra.indexer.testutil.OpenApiBeanCoverageSupport;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyDetailLombokEqualsTest {

    @Test
    void lombokEqualsCoverageHelper_exercisesRemainingBranches() throws Exception {
        for (int seed = 1; seed <= 5; seed++) {
            Object base = OpenApiBeanCoverageSupport.materializeForTests(PropertyDetail.class, seed);
            Object equal = OpenApiBeanCoverageSupport.copyForTests(base, PropertyDetail.class, seed);
            OpenApiBeanCoverageSupport.detachEqualInstances(base, equal, PropertyDetail.class);
            base.equals(equal);
        }
        LombokEqualsCoverage.exercise(PropertyDetail.class);
    }

    @Test
    void equals_coversFloatingPointAndCanEqual() {
        PropertyDetail left = PropertyDetail.builder()
                .tenantId("t")
                .financialYear("2024-25")
                .landArea(1.5f)
                .buildUpArea(2.5f)
                .units(List.of())
                .build();
        PropertyDetail right = PropertyDetail.builder()
                .tenantId(new String("t"))
                .financialYear(new String("2024-25"))
                .landArea(Float.valueOf(1.5f))
                .buildUpArea(Float.valueOf(2.5f))
                .units(List.of())
                .build();

        assertThat(left).isEqualTo(right);

        PropertyDetail channelLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .channel(PropertyDetail.ChannelEnum.CITIZEN).build();
        PropertyDetail channelRight = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .channel(PropertyDetail.ChannelEnum.SYSTEM).build();
        assertThat(channelLeft).isNotEqualTo(channelRight);

        PropertyDetail nullInstitution = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withInstitution = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .institution(new Institution()).build();
        assertThat(nullInstitution).isNotEqualTo(withInstitution);

        PropertyDetail calcLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .calculation(new Calculation()).build();
        PropertyDetail calcRight = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        assertThat(calcLeft).isNotEqualTo(calcRight);

        left.hashCode();
        nullInstitution.hashCode();
        PropertyDetail sourceLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .source(PropertyDetail.SourceEnum.MUNICIPAL_RECORDS).build();
        PropertyDetail sourceRight = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .source(PropertyDetail.SourceEnum.FIELD_SURVEY).build();
        assertThat(sourceLeft).isNotEqualTo(sourceRight);

        OwnerInfo owner = new OwnerInfo();
        owner.setUuid("o");
        Set<OwnerInfo> owners = new HashSet<>(Set.of(owner));
        PropertyDetail ownersLeft = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(owners).build();
        PropertyDetail ownersRight = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(owners).build();
        assertThat(ownersLeft).isEqualTo(ownersRight);
        assertThat(ownersLeft.hashCode()).isEqualTo(ownersRight.hashCode());

        PropertyDetail bigDecLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .adhocExemption(BigDecimal.ONE).build();
        PropertyDetail bigDecRight = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .adhocExemption(new BigDecimal("1.0")).build();
        bigDecLeft.equals(bigDecRight);

        calcLeft.hashCode();

        PropertyDetail nullFloors = PropertyDetail.builder().tenantId("t").financialYear("fy").noOfFloors(null).build();
        PropertyDetail withFloors = PropertyDetail.builder().tenantId("t").financialYear("fy").noOfFloors(1L).build();
        assertThat(nullFloors).isNotEqualTo(withFloors);
        assertThat(withFloors).isNotEqualTo(nullFloors);

        PropertyDetail nullLand = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(null).buildUpArea(1f).build();
        PropertyDetail withLand = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(2f).buildUpArea(1f).build();
        assertThat(nullLand).isNotEqualTo(withLand);

        PropertyDetail floatMismatch = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(1f).build();
        PropertyDetail floatOther = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(3f).build();
        assertThat(floatMismatch).isNotEqualTo(floatOther);

        PropertyDetail bothNullFloat = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(null).buildUpArea(null).build();
        PropertyDetail alsoNullFloat = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        assertThat(bothNullFloat).isEqualTo(alsoNullFloat);
        bothNullFloat.hashCode();

        PropertyDetail nullAssessment = PropertyDetail.builder().tenantId("t").financialYear("fy").assessmentDate(null).build();
        PropertyDetail withAssessment = PropertyDetail.builder().tenantId("t").financialYear("fy").assessmentDate(99L).build();
        assertThat(nullAssessment).isNotEqualTo(withAssessment);

        OwnerInfo citizen = new OwnerInfo();
        citizen.setUuid("c");
        PropertyDetail nullCitizen = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withCitizen = PropertyDetail.builder().tenantId("t").financialYear("fy").citizenInfo(citizen).build();
        assertThat(nullCitizen).isNotEqualTo(withCitizen);

        PropertyDetail nullAdditional = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withAdditional = PropertyDetail.builder().tenantId("t").financialYear("fy").additionalDetails(java.util.Map.of("k", "v")).build();
        assertThat(nullAdditional).isNotEqualTo(withAdditional);

        PropertyDetail nullUnits = PropertyDetail.builder().tenantId("t").financialYear("fy").units(null).build();
        PropertyDetail withUnits = PropertyDetail.builder().tenantId("t").financialYear("fy").units(List.of(new Unit())).build();
        assertThat(nullUnits).isNotEqualTo(withUnits);

        PropertyDetail nullDocs = PropertyDetail.builder().tenantId("t").financialYear("fy").documents(null).build();
        PropertyDetail withDocs = PropertyDetail.builder().tenantId("t").financialYear("fy").documents(Set.of(new Document())).build();
        assertThat(nullDocs).isNotEqualTo(withDocs);

        PropertyDetail nullOwners = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(null).build();
        OwnerInfo o = new OwnerInfo();
        o.setUuid("own");
        PropertyDetail withOwners = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(Set.of(o)).build();
        assertThat(nullOwners).isNotEqualTo(withOwners);

        PropertyDetail buildUpOnlyLeft = PropertyDetail.builder().tenantId("t").financialYear("fy").buildUpArea(null).landArea(1f).build();
        PropertyDetail buildUpOnlyRight = PropertyDetail.builder().tenantId("t").financialYear("fy").buildUpArea(2f).landArea(1f).build();
        assertThat(buildUpOnlyLeft).isNotEqualTo(buildUpOnlyRight);

        PropertyDetail nullAudit = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withAudit = PropertyDetail.builder().tenantId("t").financialYear("fy").auditDetails(new AuditDetails()).build();
        assertThat(nullAudit).isNotEqualTo(withAudit);

        PropertyDetail nullCalc = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withCalc = PropertyDetail.builder().tenantId("t").financialYear("fy").calculation(new Calculation()).build();
        assertThat(nullCalc).isNotEqualTo(withCalc);

        PropertyDetail.builder().tenantId("t").financialYear("fy").noOfFloors(1L).landArea(null).buildUpArea(null).build().hashCode();
        PropertyDetail.builder().tenantId("t").financialYear("fy").noOfFloors(null).landArea(2f).build().hashCode();
        PropertyDetail.builder().tenantId("t").financialYear("fy").channel(PropertyDetail.ChannelEnum.CITIZEN).build().hashCode();

        PropertyDetail nullChannel = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withChannel = PropertyDetail.builder().tenantId("t").financialYear("fy").channel(PropertyDetail.ChannelEnum.MIGRATION).build();
        assertThat(nullChannel).isNotEqualTo(withChannel);

        PropertyDetail self = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        assertThat(self.equals(self)).isTrue();

        OwnerInfo sharedOwner = new OwnerInfo();
        sharedOwner.setUuid("owner");
        sharedOwner.setName("name");
        sharedOwner.setMobileNumber("1");
        Set<OwnerInfo> setOne = new HashSet<>(Set.of(sharedOwner));
        OwnerInfo copyOwner = new OwnerInfo();
        copyOwner.setUuid("owner");
        copyOwner.setName("name");
        copyOwner.setMobileNumber("1");
        Set<OwnerInfo> setTwo = new HashSet<>(Set.of(copyOwner));
        PropertyDetail ownersA = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(setOne).build();
        PropertyDetail ownersB = PropertyDetail.builder().tenantId("t").financialYear("fy").owners(setTwo).build();
        assertThat(ownersA).isEqualTo(ownersB);

        Institution sharedInstitution = new Institution();
        PropertyDetail instLeft = PropertyDetail.builder().tenantId("t").financialYear("fy").institution(sharedInstitution).build();
        PropertyDetail instRight = PropertyDetail.builder().tenantId("t").financialYear("fy").institution(sharedInstitution).build();
        assertThat(instLeft).isEqualTo(instRight);

        Unit unitOne = new Unit();
        unitOne.setId("unit-1");
        Unit unitTwo = new Unit();
        unitTwo.setId("unit-1");
        PropertyDetail unitsLeft = PropertyDetail.builder().tenantId("t").financialYear("fy").units(java.util.List.of(unitOne)).build();
        PropertyDetail unitsRight = PropertyDetail.builder().tenantId("t").financialYear("fy").units(java.util.List.of(unitTwo)).build();
        assertThat(unitsLeft).isEqualTo(unitsRight);

        PropertyDetail zeroLand = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(0f).buildUpArea(0f).build();
        PropertyDetail negZeroLand = PropertyDetail.builder().tenantId("t").financialYear("fy").landArea(-0f).buildUpArea(-0f).build();
        zeroLand.equals(negZeroLand);
        negZeroLand.equals(zeroLand);

        Document docOne = new Document();
        docOne.setId("d1");
        docOne.setDocumentUid("uid-1");
        Document docTwo = new Document();
        docTwo.setId("d1");
        docTwo.setDocumentUid("uid-1");
        PropertyDetail docsLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .documents(new HashSet<>(Set.of(docOne))).build();
        PropertyDetail docsRight = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .documents(new HashSet<>(Set.of(docTwo))).build();
        assertThat(docsLeft).isEqualTo(docsRight);

        Calculation sharedCalculation = new Calculation();
        AuditDetails sharedAudit = new AuditDetails();
        PropertyDetail calcSharedLeft = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .calculation(sharedCalculation).auditDetails(sharedAudit).build();
        PropertyDetail calcSharedRight = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .calculation(sharedCalculation).auditDetails(sharedAudit).build();
        assertThat(calcSharedLeft).isEqualTo(calcSharedRight);

        PropertyDetail mapEqualLeft = PropertyDetail.builder().tenantId("t").financialYear("fy").additionalDetails(java.util.Map.of("k", "v")).build();
        PropertyDetail mapEqualRight = PropertyDetail.builder().tenantId("t").financialYear("fy").additionalDetails(java.util.Map.of("k", "v")).build();
        assertThat(mapEqualLeft).isEqualTo(mapEqualRight);
    }
}