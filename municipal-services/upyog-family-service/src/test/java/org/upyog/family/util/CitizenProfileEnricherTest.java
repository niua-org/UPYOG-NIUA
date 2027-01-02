package org.upyog.family.util;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CitizenProfileEnricherTest {

  @Test
  void enrichFamilies_noOpWhenInputsMissing() {
    RequestInfo requestInfo = RequestInfo.builder().build();
    CitizenProfileEnricher.enrichFamilies(null, mock(UserClient.class), "t", requestInfo, true);
    CitizenProfileEnricher.enrichFamilies(List.of(), mock(UserClient.class), "t", requestInfo, true);
    List<Family> families = List.of(Family.builder().members(List.of()).build());
    CitizenProfileEnricher.enrichFamilies(families, null, "t", requestInfo, true);
    assertEquals(0, families.get(0).getMembers().size());
    assertTrue(families.get(0).getHeadName() == null || families.get(0).getHeadName().isEmpty());
  }

  @Test
  void enrichFamilies_enrichesMembersAndHeadName() {
    UserClient userClient = mock(UserClient.class);
  when(userClient.searchFullProfilesByUuids(anyList(), eq("pg.citya"), any()))
        .thenReturn(Map.of(
            "m1", CitizenProfile.builder().uuid("m1").name("Member One").build(),
            "h1", CitizenProfile.builder().uuid("h1").name("Head One").build()));

    FamilyMember member = FamilyMember.builder().userUuid("m1").build();
    Family family = Family.builder()
        .tenantId("pg.citya")
        .headUserUuid("h1")
        .members(new ArrayList<>(List.of(member)))
        .build();

    CitizenProfileEnricher.enrichFamilies(List.of(family), userClient, null, RequestInfo.builder().build(), true);

    assertEquals("Member One", member.getName());
    assertEquals("Head One", family.getHeadName());
    verify(userClient).searchFullProfilesByUuids(anyList(), eq("pg.citya"), any());
  }

  @Test
  void resolveProfilesByUuids_fallsBackToBasicSearch() {
    UserClient userClient = mock(UserClient.class);
    when(userClient.searchFullProfilesByUuids(anyList(), any(), any())).thenReturn(Collections.emptyMap());
    when(userClient.searchUsersByUuids(anyList(), any()))
        .thenReturn(Map.of("u1", CitizenProfile.builder().uuid("u1").build()));

    Map<String, CitizenProfile> profiles =
        CitizenProfileEnricher.resolveProfilesByUuids(userClient, List.of("u1"), "t", RequestInfo.builder().build(), true);

    assertEquals("u1", profiles.get("u1").getUuid());
  }

  @Test
  void resolveProfilesByUuids_basicModeUsesUuidSearch() {
    UserClient userClient = mock(UserClient.class);
    when(userClient.searchUsersByUuids(anyList(), any()))
        .thenReturn(Map.of("u1", CitizenProfile.builder().uuid("u1").build()));
    Map<String, CitizenProfile> profiles =
        CitizenProfileEnricher.resolveProfilesByUuids(userClient, List.of("u1"), "t", RequestInfo.builder().build(), false);
    assertEquals("u1", profiles.get("u1").getUuid());
  }

  @Test
  void syncMemberProfiles_updatesUserClient() {
    UserClient userClient = mock(UserClient.class);
    CitizenProfile details = CitizenProfile.builder().uuid("u1").name("N").build();
    FamilyMember member = FamilyMember.builder().userUuid("u1").citizenDetails(details).build();

    CitizenProfileEnricher.syncMemberProfiles(List.of(member), userClient, "pg.citya", RequestInfo.builder().build());

    verify(userClient).updateCitizenProfile(eq(details), eq("pg.citya"), any());
    assertEquals("u1", details.getUuid());
  }
}