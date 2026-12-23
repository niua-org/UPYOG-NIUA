package org.egov.infra.indexer.custom.bpa.landInfo;

import org.egov.infra.indexer.custom.bpa.AuditDetails;
import org.egov.infra.indexer.custom.bpa.Document;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BpaLandOwnerInfoCoverageTest {

    @Test
    void builderGettersEqualsAndHelpers() {
        OwnerInfo source = fullOwner();
        OwnerInfo same = fullOwner();
        OwnerInfo other = fullOwner();
        other.setName("Other");

        assertThat(source).isEqualTo(same);
        assertThat(source).isNotEqualTo(other);
        assertThat(source.hashCode()).isEqualTo(same.hashCode());
        assertThat(source.toString()).contains("tenantId");

        OwnerInfo copy = new OwnerInfo(source);
        assertThat(copy.getUuid()).isEqualTo(source.getUuid());

        OwnerInfo target = new OwnerInfo();
        target.addUserWithoutAuditDetail(source);
        target.addUserDetail(source);
        target.addCitizenDetail(source);

        assertThat(target.getUserName()).isEqualTo(source.getUserName());
        assertThat(source.toCommonUser().getUuid()).isEqualTo(source.getUuid());
        assertThat(source.isIsPrimaryOwner()).isTrue();
        source.setIsPrimaryOwner(false);
        assertThat(source.isIsPrimaryOwner()).isFalse();

        OwnerInfo nullRelationship = fullOwner();
        nullRelationship.setRelationship(null);
        OwnerInfo withRelationship = fullOwner();
        withRelationship.setRelationship(Relationship.HUSBAND);
        assertThat(nullRelationship).isNotEqualTo(withRelationship);
        assertThat(withRelationship).isNotEqualTo(nullRelationship);

        OwnerInfo detailsLeft = fullOwner();
        OwnerInfo detailsRight = fullOwner();
        detailsRight.setAdditionalDetails("different");
        assertThat(detailsLeft).isNotEqualTo(detailsRight);
    }

    private static OwnerInfo fullOwner() {
        return OwnerInfo.builder()
                .tenantId("pg")
                .name("Owner")
                .ownerId("oid")
                .mobileNumber("9999999999")
                .gender("M")
                .fatherOrHusbandName("F")
                .correspondenceAddress("addr")
                .isPrimaryOwner(true)
                .ownerShipPercentage(BigDecimal.ONE)
                .ownerType("INDIVIDUAL")
                .institutionId("inst")
                .documents(List.of(new Document()))
                .relationship(Relationship.FATHER)
                .additionalDetails("extra")
                .id(1L)
                .uuid("uuid-1")
                .userName("u1")
                .password("p")
                .salutation("Mr")
                .emailId("e@e.com")
                .altContactNumber("8888888888")
                .pan("pan")
                .aadhaarNumber("aad")
                .permanentAddress("pa")
                .permanentCity("pc")
                .permanentPincode("111111")
                .correspondenceCity("cc")
                .correspondencePincode("222222")
                .active(true)
                .dob(1L)
                .pwdExpiryDate(2L)
                .locale("en_IN")
                .type("CITIZEN")
                .signature("sig")
                .accountLocked(false)
                .bloodGroup("O+")
                .identificationMark("mark")
                .photo("photo")
                .otpReference("otp")
                .auditDetails(new AuditDetails())
                .build();
    }
}