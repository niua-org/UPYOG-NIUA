package org.egov.user.web.contract;

import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.UserDocument;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.web.contract.profile.ProfileIncludeEntity;
import org.egov.user.testsupport.FixedTestTime;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserSearchResponseContentTest {

    @Test
    void constructor_nullUser_isNoOp() {
        UserSearchResponseContent content = new UserSearchResponseContent(null, EnumSet.of(ProfileIncludeEntity.PROFILE));
        assertNull(content.getId());
    }

    @Test
    void constructor_coreFieldsAlwaysMapped() {
        User user = baseUser();

        UserSearchResponseContent content = new UserSearchResponseContent(user, Collections.emptySet());

        assertEquals(user.getId(), content.getId());
        assertEquals(user.getUuid(), content.getUuid());
        assertEquals(user.getUsername(), content.getUserName());
        assertEquals(user.getTenantId(), content.getTenantId());
        assertEquals(user.getType(), content.getType());
        assertNull(content.getName());
    }

    @Test
    void constructor_profileInclude_mapsDemographics() {
        User user = baseUser();

        UserSearchResponseContent content = new UserSearchResponseContent(
                user, EnumSet.of(ProfileIncludeEntity.PROFILE));

        assertEquals(user.getName(), content.getName());
        assertEquals(user.getGender().toString(), content.getGender());
        assertEquals(user.getBloodGroup().getValue(), content.getBloodGroup());
        assertEquals(user.getGuardian(), content.getFatherOrHusbandName());
        assertEquals(GuardianRelation.FATHER, content.getRelationship());
        assertThat(content.getRoles()).hasSize(1);
    }

    @Test
    void constructor_addressAndDocumentIncludes() {
        User user = baseUser();
        user.setAddresses(Set.of(Address.builder().type(AddressType.PERMANENT).city("City").build()));
        user.setDocuments(List.of(UserDocument.builder().documentType("PAN").build()));

        UserSearchResponseContent withAddress = new UserSearchResponseContent(
                user, EnumSet.of(ProfileIncludeEntity.ADDRESS));
        UserSearchResponseContent withDocs = new UserSearchResponseContent(
                user, EnumSet.of(ProfileIncludeEntity.DOCUMENT));

        assertThat(withAddress.getAddresses()).hasSize(1);
        assertNull(withAddress.getDocuments());
        assertThat(withDocs.getDocuments()).hasSize(1);
        assertNull(withDocs.getAddresses());
    }

    @Test
    void legacyConstructor_includesProfileByDefault() {
        User user = baseUser();

        UserSearchResponseContent content = new UserSearchResponseContent(user);

        assertEquals(user.getName(), content.getName());
    }

    @Test
    void toUser_roundTrip_andCustomGetters() {
        UserSearchResponseContent content = new UserSearchResponseContent(baseUser());
        content.setBloodGroup("O_POSITIVE");
        content.setAlternatemobilenumber("8888888888");
        content.setPermanentAddress("Perm");
        content.setPermanentCity("PCity");
        content.setPermanentPinCode("110001");
        content.setCorrespondenceAddress("Corr");
        content.setCorrespondenceCity("CCity");
        content.setCorrespondencePinCode("110002");
        content.setRoles(Set.of(RoleRequest.builder().code("CITIZEN").name("Citizen").build()));

        User roundTrip = content.toUser();

        assertEquals(content.getId(), roundTrip.getId());
        assertEquals("8888888888", content.getAlternateMobileNumber());
        assertEquals(content.getFatherOrHusbandName(), content.getGuardian());
        assertEquals("FATHER", content.getGuardianRelation());
        assertEquals("PCity", roundTrip.getPermanentAddress().getCity());
        assertThat(roundTrip.getRoles()).hasSize(1);
    }

    @Test
    void toUser_nullRoles_initializesEmptySet() {
        UserSearchResponseContent content = new UserSearchResponseContent(baseUser());
        content.setBloodGroup("O_POSITIVE");
        content.setRoles(null);

        User user = content.toUser();

        assertThat(user.getRoles()).isEmpty();
    }

    @Test
    void toUser_invalidGender_throws() {
        UserSearchResponseContent content = new UserSearchResponseContent(baseUser());
        content.setGender("NOT_A_GENDER");

        assertThrows(RuntimeException.class, content::toUser);
    }

    @Test
    void noArgsConstructor_andSetters() {
        UserSearchResponseContent content = new UserSearchResponseContent();
        content.setId(1L);
        content.setUserName("user");
        content.setName("Name");
        content.setDigilockerid("digi-1");

        assertEquals("digi-1", content.getDigilockerid());
        assertEquals("Name", content.getName());
    }

    private static User baseUser() {
        Set<Role> roles = new HashSet<>();
        roles.add(Role.builder().code("CITIZEN").name("Citizen").build());
        return User.builder()
                .id(7L)
                .uuid("uuid-7")
                .username("alice")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .active(true)
                .name("Alice")
                .gender(Gender.FEMALE)
                .bloodGroup(BloodGroup.O_POSITIVE)
                .mobileNumber("9999999999")
                .guardian("Father Name")
                .guardianRelation(GuardianRelation.FATHER)
                .createdBy(1L)
                .createdDate(FixedTestTime.asDate())
                .lastModifiedBy(2L)
                .lastModifiedDate(FixedTestTime.asDate())
                .roles(roles)
                .build();
    }
}