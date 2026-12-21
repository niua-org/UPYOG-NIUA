package org.egov.infra.indexer.custom.pt;

import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OwnerInfoCoverageTest {

    @Test
    void contractUserConstructor_mapsRoles() {
        User user = User.builder()
                .id(1L)
                .uuid("uuid-1")
                .tenantId("pg.citya")
                .userName("u1")
                .name("Owner")
                .type("CITIZEN")
                .mobileNumber("9999999999")
                .emailId("a@b.com")
                .roles(List.of(Role.builder().id(1L).code("CITIZEN").name("Citizen").build()))
                .build();

        OwnerInfo owner = new OwnerInfo(user);

        assertThat(owner.getUuid()).isEqualTo("uuid-1");
        assertThat(owner.getRoles()).hasSize(1);
        assertThat(owner.getRoles().get(0).getCode()).isEqualTo("CITIZEN");
    }

    @Test
    void addUserDetailAndCitizenDetail_copyFields() {
        org.egov.infra.indexer.custom.pt.User source = new org.egov.infra.indexer.custom.pt.User();
        source.setUuid("uuid-2");
        source.setName("N");
        source.setMobileNumber("8888888888");
        source.setTenantId("pg.citya");
        source.setUserName("u2");

        OwnerInfo owner = new OwnerInfo();
        owner.addUserDetail(source);
        owner.addCitizenDetail(source);

        assertThat(owner.getUuid()).isEqualTo("uuid-2");
        assertThat(owner.getName()).isEqualTo("N");
    }

    @Test
    void addDocumentsItem_initializesSetWhenNull() {
        OwnerInfo owner = new OwnerInfo();
        owner.addDocumentsItem(new Document());

        assertThat(owner.getDocuments()).hasSize(1);
    }

    @Test
    void equals_considersUuidNameAndMobile() {
        OwnerInfo left = new OwnerInfo();
        left.setUuid("u");
        left.setName("a");
        left.setMobileNumber("1");

        OwnerInfo right = new OwnerInfo();
        right.setUuid("u");
        right.setName("a");
        right.setMobileNumber("1");

        assertThat(left).isEqualTo(right);
        assertThat(left.equals(null)).isFalse();
        assertThat(left.equals("other")).isFalse();

        right.setMobileNumber("2");
        assertThat(left).isNotEqualTo(right);
    }

    @Test
    void equals_exercisesSuperAndNullFieldBranches() {
        OwnerInfo left = new OwnerInfo();
        left.setUuid(null);
        left.setName("n");
        left.setMobileNumber("1");

        OwnerInfo right = new OwnerInfo();
        right.setUuid("u");
        right.setName("n");
        right.setMobileNumber("1");

        assertThat(left.equals(right)).isFalse();
        assertThat(right.equals(left)).isFalse();
        assertThat(left.equals(left)).isTrue();
        OwnerInfo nameMismatch = new OwnerInfo();
        nameMismatch.setUuid("u");
        nameMismatch.setName("other");
        nameMismatch.setMobileNumber("1");
        assertThat(left).isNotEqualTo(nameMismatch);

        OwnerInfo nullName = new OwnerInfo();
        nullName.setUuid("u");
        nullName.setMobileNumber("1");
        OwnerInfo named = new OwnerInfo();
        named.setUuid("u");
        named.setName("visible");
        named.setMobileNumber("1");
        assertThat(nullName.equals(named)).isFalse();
        assertThat(named.equals(nullName)).isFalse();

        OwnerInfo uuidMismatch = new OwnerInfo();
        uuidMismatch.setUuid("other");
        uuidMismatch.setName("a");
        uuidMismatch.setMobileNumber("1");
        assertThat(left).isNotEqualTo(uuidMismatch);

        OwnerInfo superMismatch = new OwnerInfo();
        superMismatch.setUuid("u");
        superMismatch.setName("n");
        superMismatch.setMobileNumber("1");
        superMismatch.setEmailId("different@email");
        assertThat(superMismatch).isNotEqualTo(left);

        OwnerInfo bothNullUuid = new OwnerInfo();
        OwnerInfo stillNullUuid = new OwnerInfo();
        bothNullUuid.setName("n");
        bothNullUuid.setMobileNumber("1");
        stillNullUuid.setName("n");
        stillNullUuid.setMobileNumber("1");
        assertThat(bothNullUuid).isEqualTo(stillNullUuid);

        OwnerInfo uuidOnly = new OwnerInfo();
        uuidOnly.setUuid("u");
        OwnerInfo uuidAndName = new OwnerInfo();
        uuidAndName.setUuid("u");
        uuidAndName.setName("same");
        assertThat(uuidOnly).isNotEqualTo(uuidAndName);

        OwnerInfo mobileDiff = new OwnerInfo();
        mobileDiff.setUuid("u");
        mobileDiff.setName("n");
        mobileDiff.setMobileNumber("9");
        OwnerInfo mobileRef = new OwnerInfo();
        mobileRef.setUuid("u");
        mobileRef.setName("n");
        mobileRef.setMobileNumber("1");
        assertThat(mobileDiff).isNotEqualTo(mobileRef);

        left.hashCode();
        right.hashCode();
    }

    @Test
    void addRolesItem_initializesRolesWhenNull() {
        OwnerInfo owner = new OwnerInfo();
        owner.addRolesItem(new org.egov.infra.indexer.custom.pt.Role());
        assertThat(owner.getRoles()).hasSize(1);
    }

    @Test
    void relationshipEnum_fromValue_acceptsKnownValues() {
        assertThat(OwnerInfo.RelationshipEnum.fromValue("father")).isEqualTo(OwnerInfo.RelationshipEnum.FATHER);
        assertThat(OwnerInfo.RelationshipEnum.fromValue("unknown")).isNull();
        assertThat(OwnerInfo.RelationshipEnum.FATHER.toString()).isEqualTo("FATHER");
    }

    @Test
    void roleWrapperConstructor_copiesContractRole() {
        Role role = Role.builder().id(7L).code("TL").name("Team Lead").build();
        org.egov.infra.indexer.custom.pt.Role wrapped = new org.egov.infra.indexer.custom.pt.Role(role);
        assertThat(wrapped.getCode()).isEqualTo("TL");
        assertThat(wrapped.getName()).isEqualTo("Team Lead");
        assertThat(wrapped.getId()).isEqualTo(7L);
    }

    @Test
    void builderConstructor_setsOwnerFields() {
        OwnerInfo owner = OwnerInfo.builder()
                .uuid("u")
                .name("n")
                .mobileNumber("1")
                .tenantId("pg")
                .isPrimaryOwner(true)
                .ownerShipPercentage(50d)
                .ownerType("INDIVIDUAL")
                .institutionId("inst")
                .documents(Set.of(new Document()))
                .relationship(OwnerInfo.RelationshipEnum.HUSBAND)
                .build();

        assertThat(owner.getIsPrimaryOwner()).isTrue();
        assertThat(owner.getRelationship()).isEqualTo(OwnerInfo.RelationshipEnum.HUSBAND);
    }
}