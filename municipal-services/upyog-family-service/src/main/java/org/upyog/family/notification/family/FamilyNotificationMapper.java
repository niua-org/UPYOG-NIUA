package org.upyog.family.notification.family;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationRecipientScope;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.notification.spi.NotificationContextMapper;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.Workflow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Builds a {@link NotificationContext} from a family create or update event.
 * Events without a workflow action or persisted application status are ignored.
 */
@Component
@Slf4j
public class FamilyNotificationMapper implements NotificationContextMapper<FamilyRequest> {

    private final NotificationSettings settings;
    private final UserClient userClient;

    /**
     * @param settings   notification configuration
     * @param userClient egov-user client used to resolve verified contact details
     */
    public FamilyNotificationMapper(NotificationSettings settings, UserClient userClient) {
        this.settings = settings;
        this.userClient = userClient;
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
        List<NotificationRecipient> recipients = recipients(family, request.getRequestInfo());
        if (recipients.isEmpty()) {
            log.info("{} No reachable members for family {}", settings.resolvedLogTag(), family.getFamilyId());
            return Optional.empty();
        }

        String portalPath = "upyog-ui/citizen/family/family-summary/" + StringUtils.defaultString(family.getFamilyId());
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("APPLICATION_NUMBER", StringUtils.defaultString(family.getApplicationNo()));
        placeholders.put("FAMILY_ID", StringUtils.defaultString(family.getFamilyId()));
        placeholders.put("STATUS", status);
        placeholders.put("ACTION", action);
        placeholders.put("TENANT", StringUtils.defaultString(family.getTenantId()));
        placeholders.put("PORTAL_LINK", settings.joinUiPath(portalPath));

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

    private List<NotificationRecipient> recipients(Family family, RequestInfo requestInfo) {
        List<NotificationRecipient> recipients = new ArrayList<>();
        if (family.getMembers() == null) {
            return recipients;
        }
        NotificationRecipientScope scope = settings.recipientScope();
        String applicantUuid = applicantUuid(requestInfo);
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
                    .build());
        }
        return enrich(recipients, requestInfo);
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
        if (StringUtils.isNotBlank(recipient.getUserUuid())) {
            if (profile == null) {
                return NotificationRecipient.builder()
                        .userUuid(recipient.getUserUuid())
                        .name(StringUtils.defaultIfBlank(recipient.getName(), "Citizen"))
                        .build();
            }
            return NotificationRecipient.builder()
                    .userUuid(recipient.getUserUuid())
                    .name(StringUtils.defaultIfBlank(profile.getName(), "Citizen"))
                    .mobileNumber(profile.getMobileNumber())
                    .emailId(profile.getEmailId())
                    .build();
        }
        return NotificationRecipient.builder()
                .userUuid(recipient.getUserUuid())
                .name(StringUtils.defaultIfBlank(recipient.getName(), "Citizen"))
                .mobileNumber(recipient.getMobileNumber())
                .emailId(recipient.getEmailId())
                .build();
    }
}