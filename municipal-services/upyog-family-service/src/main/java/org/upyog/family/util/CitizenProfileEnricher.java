package org.upyog.family.util;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Shared helper for resolving and enriching citizen demographics, addresses, and KYC documents
 * from {@link UserClient} across family and dashboard services.
 */
public final class CitizenProfileEnricher {

    private CitizenProfileEnricher() {
    }

    /**
     * Collects distinct member and head user UUIDs, fetches citizen profiles from {@link UserClient}
     * (full V2 profile + documents when {@code full} is {@code true}, or basic search otherwise),
     * and populates member demographic fields and {@code headName} on each {@link Family}.
     *
     * @param families    family aggregates to enrich
     * @param userClient  client communicating with {@code egov-user}
     * @param tenantId    optional tenant scope overriding {@code families.get(0).getTenantId()}
     * @param requestInfo request context envelope
     * @param full        true to resolve full V2 profiles and KYC documents; false for basic profiles
     */
    public static void enrichFamilies(List<Family> families,
                                      UserClient userClient,
                                      String tenantId,
                                      RequestInfo requestInfo,
                                      boolean full) {
        if (families == null || families.isEmpty() || userClient == null) {
            return;
        }

        List<String> allMemberUuids = collectMemberAndHeadUuids(families);
        if (allMemberUuids.isEmpty()) {
            return;
        }

        String effectiveTenant = StringUtils.isNotBlank(tenantId) ? tenantId : families.get(0).getTenantId();
        Map<String, CitizenProfile> profileMap = resolveProfilesByUuids(
                userClient, allMemberUuids, effectiveTenant, requestInfo, full);
        applyResolvedProfiles(families, profileMap);
    }

    private static List<String> collectMemberAndHeadUuids(List<Family> families) {
        List<String> allMemberUuids = new ArrayList<>(families.stream()
                .filter(f -> f.getMembers() != null)
                .flatMap(f -> f.getMembers().stream())
                .map(FamilyMember::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList());
        for (Family f : families) {
            if (StringUtils.isNotBlank(f.getHeadUserUuid()) && !allMemberUuids.contains(f.getHeadUserUuid())) {
                allMemberUuids.add(f.getHeadUserUuid());
            }
        }
        return allMemberUuids;
    }

    private static void applyResolvedProfiles(List<Family> families, Map<String, CitizenProfile> profileMap) {
        if (profileMap == null || profileMap.isEmpty()) {
            return;
        }
        for (Family family : families) {
            enrichFamilyMembersFromProfileMap(family, profileMap);
            applyHeadNameFromProfileMap(family, profileMap);
        }
    }

    private static void enrichFamilyMembersFromProfileMap(Family family, Map<String, CitizenProfile> profileMap) {
        if (family.getMembers() == null) {
            return;
        }
        for (FamilyMember member : family.getMembers()) {
            CitizenProfile profile = profileMap.get(member.getUserUuid());
            if (profile != null) {
                member.enrichFromCitizenProfile(profile);
            }
        }
        family.enrichHeadName();
    }

    private static void applyHeadNameFromProfileMap(Family family, Map<String, CitizenProfile> profileMap) {
        if (StringUtils.isNotBlank(family.getHeadName()) || StringUtils.isBlank(family.getHeadUserUuid())) {
            return;
        }
        CitizenProfile headProfile = profileMap.get(family.getHeadUserUuid());
        if (headProfile != null && StringUtils.isNotBlank(headProfile.getName())) {
            family.setHeadName(headProfile.getName());
        }
    }

    /**
     * Resolves citizen profiles for the specified UUIDs in full mode (with fallback to basic UUID search)
     * or basic mode.
     *
     * @param userClient  client communicating with {@code egov-user}
     * @param uuids       list of citizen UUIDs
     * @param tenantId    optional tenant identifier
     * @param requestInfo request context envelope
     * @param full        true for full V2 profiles and KYC documents; false for basic profiles
     * @return map of citizen UUID to {@link CitizenProfile}; never {@code null}
     */
    public static Map<String, CitizenProfile> resolveProfilesByUuids(UserClient userClient,
                                                                     List<String> uuids,
                                                                     String tenantId,
                                                                     RequestInfo requestInfo,
                                                                     boolean full) {
        if (userClient == null || uuids == null || uuids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, CitizenProfile> profiles = full ? userClient.searchFullProfilesByUuids(uuids, tenantId, requestInfo) : null;
        if (profiles == null || profiles.isEmpty()) {
            profiles = userClient.searchUsersByUuids(uuids, requestInfo);
        }
        return profiles != null ? profiles : Collections.emptyMap();
    }

    /**
     * Synchronizes updated citizen demographic details (e.g. email, parent/spouse names,
     * caste, specially-abled status) from {@link FamilyMember#getCitizenDetails()} to {@code egov-user}
     * via {@link UserClient#updateCitizenProfile}.
     *
     * @param members     family members whose {@code citizenDetails} may carry updates
     * @param userClient  client communicating with {@code egov-user}
     * @param tenantId    family tenant identifier
     * @param requestInfo request context envelope
     */
    public static void syncMemberProfiles(List<FamilyMember> members,
                                          UserClient userClient,
                                          String tenantId,
                                          RequestInfo requestInfo) {
        if (members == null || members.isEmpty() || userClient == null) {
            return;
        }
        for (FamilyMember member : members) {
            if (member == null || StringUtils.isBlank(member.getUserUuid()) || member.getCitizenDetails() == null) {
                continue;
            }
            CitizenProfile profile = member.getCitizenDetails();
            if (StringUtils.isBlank(profile.getUuid())) {
                profile.setUuid(member.getUserUuid());
            }
            if (StringUtils.isBlank(profile.getPhoto()) && StringUtils.isNotBlank(member.getPhoto())) {
                profile.setPhoto(member.getPhoto());
            }
            String effectiveTenant = StringUtils.isNotBlank(member.getTenantId()) ? member.getTenantId() : tenantId;
            userClient.updateCitizenProfile(profile, effectiveTenant, requestInfo);
        }
    }
}
