package org.upyog.family.notification.family;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.NotificationPlaceholderKeys;
import org.upyog.family.notification.config.NotificationRecipientScope;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.model.NotificationRecipientAudience;
import org.upyog.family.notification.spi.NotificationContextMapper;
import org.upyog.family.notification.support.FamilyCertificateUrls;
import org.upyog.family.notification.support.NotificationPortalLinks;
import org.upyog.family.notification.support.NotificationRecipientNames;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.Workflow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds a {@link NotificationContext} from a family create or update event.
 * Events without a workflow action or persisted application status are ignored.
 */
@Component
@Slf4j
public class FamilyNotificationMapper implements NotificationContextMapper<FamilyRequest> {

    private final NotificationSettings settings;
    private final UserClient userClient;
    private final FileStoreClient fileStoreClient;

    /**
     * @param settings        notification configuration
     * @param userClient      egov-user client used to resolve verified contact details
     * @param fileStoreClient optional filestore client used to resolve certificate download URLs on approval
     */
    public FamilyNotificationMapper(NotificationSettings settings, UserClient userClient,
                                    FileStoreClient fileStoreClient) {
        this.settings = settings;
        this.userClient = userClient;
        this.fileStoreClient = fileStoreClient;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<NotificationContext> map(FamilyRequest request) {
        return fromInternal(request);
    }

    /**
     * @param request family event published on the create or update topic
     * @return context when the event is a workflow transition with at least one recipient
     * @deprecated use {@link #map(FamilyRequest)}
     */
    @Deprecated
    public Optional<NotificationContext> from(FamilyRequest request) {
        return map(request);
    }

    private Optional<NotificationContext> fromInternal(FamilyRequest request) {
        if (request == null || request.getFamily() == null) {
            return Optional.empty();
        }
        Family family = request.getFamily();
        Workflow workflow = family.getWorkflow();
        if (workflow == null || StringUtils.isBlank(workflow.getAction())) {
            return Optional.empty();
        }
        if (StringUtils.isBlank(family.getApplicationStatus())) {
            return Optional.empty();
        }

        String action = workflow.getAction().trim().toUpperCase(Locale.ROOT);
        String status = family.getApplicationStatus().trim().toUpperCase(Locale.ROOT);
        List<NotificationRecipient> recipients = recipients(family, workflow, request.getRequestInfo());
        if (recipients.isEmpty()) {
            log.info("{} No reachable recipients for family {}", settings.resolvedLogTag(), family.getFamilyId());
            return Optional.empty();
        }

        NotificationContext linkContext = NotificationContext.builder()
                .tenantId(family.getTenantId())
                .applicationNumber(family.getApplicationNo())
                .referenceId(family.getFamilyId())
                .businessService(settings.getBusinessService())
                .build();

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put(NotificationPlaceholderKeys.APPLICATION_NUMBER,
                StringUtils.defaultString(family.getApplicationNo()));
        placeholders.put(NotificationPlaceholderKeys.FAMILY_ID, StringUtils.defaultString(family.getFamilyId()));
        placeholders.put(NotificationPlaceholderKeys.STATUS, status);
        placeholders.put(NotificationPlaceholderKeys.ACTION, action);
        placeholders.put(NotificationPlaceholderKeys.TENANT, StringUtils.defaultString(family.getTenantId()));
        placeholders.put(NotificationPlaceholderKeys.PORTAL_LINK,
                NotificationPortalLinks.portalLink(settings, linkContext));
        placeholders.put(NotificationPlaceholderKeys.CERTIFICATE_URL,
                FamilyCertificateUrls.certificateUrl(family, fileStoreClient, settings));

        return Optional.of(NotificationContext.builder()
                .requestInfo(request.getRequestInfo())
                .tenantId(family.getTenantId())
                .moduleCode(settings.getBusinessModule())
                .businessService(settings.getBusinessService())
                .action(action)
                .applicationStatus(status)
                .applicationNumber(family.getApplicationNo())
                .referenceId(family.getFamilyId())
                .placeholders(placeholders)
                .recipients(recipients)
                .eventName(settings.getEventName())
                .eventPostedBy(settings.getEventPostedBy())
                .build());
    }

    private List<NotificationRecipient> recipients(Family family, Workflow workflow, RequestInfo requestInfo) {
        List<NotificationRecipient> recipients = new ArrayList<>();
        NotificationRecipientScope scope = settings.recipientScope();
        String applicantUuid = applicantUuid(requestInfo);
        if (family.getMembers() != null) {
            for (FamilyMember member : family.getMembers()) {
                if (member == null || Boolean.FALSE.equals(member.getActive())) {
                    continue;
                }
                if (!matchesScope(member, family, applicantUuid, scope)) {
                    continue;
                }
                if (StringUtils.isBlank(member.getUserUuid()) && StringUtils.isBlank(member.getMobileNumber())) {
                    continue;
                }
                String name = StringUtils.defaultString(member.getName());
                recipients.add(NotificationRecipient.builder()
                        .userUuid(member.getUserUuid())
                        .name(name)
                        .mobileNumber(member.getMobileNumber())
                        .audience(NotificationRecipientAudience.CITIZEN)
                        .build());
            }
        }
        appendEmployeeActor(recipients, scope, requestInfo);
        appendWorkflowAssignees(recipients, workflow);
        return enrich(recipients, requestInfo);
    }

    private void appendEmployeeActor(List<NotificationRecipient> recipients, NotificationRecipientScope scope,
                                     RequestInfo requestInfo) {
        if (scope != NotificationRecipientScope.HOF_AND_APPLICANT || requestInfo == null
                || requestInfo.getUserInfo() == null) {
            return;
        }
        User actor = requestInfo.getUserInfo();
        if (!FamilyConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(actor.getType())) {
            return;
        }
        if (StringUtils.isBlank(actor.getUuid()) || containsUuid(recipients, actor.getUuid())) {
            return;
        }
        recipients.add(NotificationRecipient.builder()
                .userUuid(actor.getUuid())
                .name(actor.getName())
                .audience(NotificationRecipientAudience.EMPLOYEE)
                .build());
    }

    private static void appendWorkflowAssignees(List<NotificationRecipient> recipients, Workflow workflow) {
        if (workflow == null || workflow.getAssignes() == null) {
            return;
        }
        Set<String> seen = new HashSet<>();
        for (NotificationRecipient recipient : recipients) {
            if (StringUtils.isNotBlank(recipient.getUserUuid())) {
                seen.add(recipient.getUserUuid());
            }
        }
        for (String assigneeUuid : workflow.getAssignes()) {
            if (StringUtils.isBlank(assigneeUuid) || seen.contains(assigneeUuid)) {
                continue;
            }
            seen.add(assigneeUuid);
            recipients.add(NotificationRecipient.builder()
                    .userUuid(assigneeUuid)
                    .audience(NotificationRecipientAudience.EMPLOYEE)
                    .build());
        }
    }

    private static boolean containsUuid(List<NotificationRecipient> recipients, String uuid) {
        return recipients.stream().anyMatch(r -> StringUtils.equals(r.getUserUuid(), uuid));
    }

    private static String applicantUuid(RequestInfo requestInfo) {
        if (requestInfo == null) {
            return null;
        }
        User user = requestInfo.getUserInfo();
        return user == null ? null : user.getUuid();
    }

    private static boolean matchesScope(FamilyMember member, Family family, String applicantUuid,
                                        NotificationRecipientScope scope) {
        if (scope == NotificationRecipientScope.ALL_MEMBERS) {
            return true;
        }
        boolean isHead = Boolean.TRUE.equals(member.getIsHead())
                || StringUtils.equals(member.getUserUuid(), family.getHeadUserUuid());
        if (scope == NotificationRecipientScope.HOF) {
            return isHead;
        }
        if (scope == NotificationRecipientScope.HOF_AND_APPLICANT) {
            return isHead || StringUtils.equals(member.getUserUuid(), applicantUuid);
        }
        return true;
    }

    private List<NotificationRecipient> enrich(List<NotificationRecipient> recipients, RequestInfo requestInfo) {
        List<String> uuids = recipients.stream()
                .map(NotificationRecipient::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (uuids.isEmpty() || userClient == null) {
            return finalizeWithoutProfile(recipients);
        }
        Map<String, CitizenProfile> profiles;
        try {
            profiles = userClient.searchUsersByUuids(uuids, requestInfo);
        } catch (Exception ex) {
            log.warn("{} Citizen lookup failed; skipping contact data derived from the event: {}",
                    settings.resolvedLogTag(), ex.getMessage());
            return finalizeWithoutProfile(recipients);
        }
        if (profiles == null || profiles.isEmpty()) {
            return finalizeWithoutProfile(recipients);
        }
        List<NotificationRecipient> enriched = new ArrayList<>();
        for (NotificationRecipient recipient : recipients) {
            if (StringUtils.isNotBlank(recipient.getUserUuid())) {
                CitizenProfile profile = profiles.get(recipient.getUserUuid());
                enriched.add(buildTrustedRecipient(recipient, profile));
            } else {
                enriched.add(recipient);
            }
        }
        return enriched;
    }

    private List<NotificationRecipient> finalizeWithoutProfile(List<NotificationRecipient> recipients) {
        List<NotificationRecipient> result = new ArrayList<>();
        for (NotificationRecipient recipient : recipients) {
            result.add(buildTrustedRecipient(recipient, null));
        }
        return result;
    }

    private NotificationRecipient buildTrustedRecipient(NotificationRecipient recipient, CitizenProfile profile) {
        NotificationRecipientAudience audience = recipient.getAudience() == null
                ? NotificationRecipientAudience.CITIZEN
                : recipient.getAudience();
        if (StringUtils.isNotBlank(recipient.getUserUuid())) {
            if (profile == null) {
                NotificationRecipient partial = NotificationRecipient.builder()
                        .userUuid(recipient.getUserUuid())
                        .name(recipient.getName())
                        .audience(audience)
                        .build();
                return NotificationRecipient.builder()
                        .userUuid(partial.getUserUuid())
                        .name(NotificationRecipientNames.displayName(partial))
                        .audience(audience)
                        .build();
            }
            NotificationRecipient withProfile = NotificationRecipient.builder()
                    .userUuid(recipient.getUserUuid())
                    .name(StringUtils.defaultIfBlank(profile.getName(), recipient.getName()))
                    .mobileNumber(profile.getMobileNumber())
                    .emailId(profile.getEmailId())
                    .audience(audience)
                    .build();
            return NotificationRecipient.builder()
                    .userUuid(withProfile.getUserUuid())
                    .name(NotificationRecipientNames.displayName(withProfile))
                    .mobileNumber(withProfile.getMobileNumber())
                    .emailId(withProfile.getEmailId())
                    .audience(audience)
                    .build();
        }
        NotificationRecipient local = NotificationRecipient.builder()
                .userUuid(recipient.getUserUuid())
                .name(recipient.getName())
                .mobileNumber(recipient.getMobileNumber())
                .emailId(recipient.getEmailId())
                .audience(audience)
                .build();
        return NotificationRecipient.builder()
                .userUuid(local.getUserUuid())
                .name(NotificationRecipientNames.displayName(local))
                .mobileNumber(local.getMobileNumber())
                .emailId(local.getEmailId())
                .audience(audience)
                .build();
    }
}