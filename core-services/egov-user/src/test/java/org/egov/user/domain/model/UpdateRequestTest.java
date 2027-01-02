package org.egov.user.domain.model;

import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.web.contract.RoleRequest;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateRequestTest {

    @Test
    void builder_roundTrip_gettersAndSetters() {
        UpdateRequest request = UpdateRequest.builder()
                .id(1L)
                .userName("user")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .active(true)
                .build();

        request.setName("Name");
        assertEquals("Name", request.getName());
        assertEquals("user", request.getUserName());
        assertEquals("pb", request.getTenantId());
    }

    @Test
    void constructor_mapsUserFields() {
        User user = sampleUser();

        UpdateRequest request = new UpdateRequest(user);

        assertEquals(user.getId(), request.getId());
        assertEquals(user.getUsername(), request.getUserName());
        assertEquals(user.getName(), request.getName());
        assertEquals(user.getGender().toString(), request.getGender());
        assertEquals(user.getBloodGroup().getValue(), request.getBloodGroup());
        assertEquals(user.getGuardian(), request.getFatherOrHusbandName());
        assertEquals(user.getUuid(), request.getUuid());
        assertThat(request.getRoles()).hasSize(1);
        assertEquals("CITIZEN", request.getRoles().iterator().next().getCode());
    }

    @Test
    void toDomain_create_defaultsActiveAndAccountLockedWhenNull() {
        UpdateRequest request = UpdateRequest.builder()
                .userName("new-user")
                .name("New User")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .gender("MALE")
                .bloodGroup("A_POSITIVE")
                .permanentCity("City")
                .permanentAddress("Line 1")
                .permanentPinCode("110001")
                .correspondenceCity("City2")
                .correspondenceAddress("Line 2")
                .correspondencePinCode("110002")
                .roles(Collections.singleton(RoleRequest.builder().code("CITIZEN").name("Citizen").build()))
                .build();

        User domain = request.toDomain(99L, true);

        assertNotNull(domain);
        assertFalse(domain.getActive());
        assertFalse(domain.getAccountLocked());
        assertEquals(99L, domain.getLoggedInUserId());
        assertEquals(Gender.MALE, domain.getGender());
        assertEquals(BloodGroup.A_POSITIVE, domain.getBloodGroup());
        assertEquals(AddressType.PERMANENT, domain.getPermanentAddress().getType());
        assertEquals(AddressType.CORRESPONDENCE, domain.getCorrespondenceAddress().getType());
        assertNotNull(domain.getLastModifiedDate());
        assertNotNull(domain.getCreatedDate());
    }

    @Test
    void toDomain_update_preservesProvidedActiveFlags() {
        UpdateRequest request = UpdateRequest.builder()
                .userName("user")
                .active(true)
                .accountLocked(true)
                .build();

        User domain = request.toDomain(1L, false);

        assertTrue(domain.getActive());
        assertTrue(domain.getAccountLocked());
    }

    @Test
    void toDomain_resolvesBloodGroupFromDisplayValue() {
        UpdateRequest request = UpdateRequest.builder()
                .bloodGroup("A+")
                .build();

        User domain = request.toDomain(1L, false);

        assertEquals(BloodGroup.A_POSITIVE, domain.getBloodGroup());
    }

    @Test
    void toDomain_nullRoles_yieldsNullDomainRoles() {
        UpdateRequest request = UpdateRequest.builder()
                .userName("user")
                .roles(null)
                .build();

        User domain = request.toDomain(1L, false);

        assertTrue(domain.getRoles() == null || domain.getRoles().isEmpty());
    }

    private static User sampleUser() {
        Calendar c = org.egov.user.testsupport.FixedTestTime.utcCalendar();
        c.set(1990, Calendar.JANUARY, 15, 10, 0, 0);
        Date date = c.getTime();
        Set<Role> roles = new HashSet<>();
        roles.add(Role.builder().code("CITIZEN").name("Citizen").build());

        return User.builder()
                .id(10L)
                .uuid("uuid-10")
                .username("sample_user")
                .name("Sample User")
                .gender(Gender.FEMALE)
                .bloodGroup(BloodGroup.A_POSITIVE)
                .mobileNumber("9999999999")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .active(true)
                .guardian("Guardian")
                .roles(roles)
                .dob(date)
                .passwordExpiryDate(date)
                .createdDate(date)
                .lastModifiedDate(date)
                .build();
    }
}