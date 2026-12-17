package org.upyog.family.notification.family;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.notification.model.NotificationRecipient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.FamilyConstants;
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
 * Events without a workflow action (split, merge, plain edits) are ignored.
 */
@Component
@Slf4j
public class FamilyNotificationMapper {

    private final NotificationSettings settings;
    private final UserClient userClient;

    public FamilyNotificationMapper(NotificationSettings settings, UserClient userClient) {
        this.settings = settings;
        this.userClient = userClient;
    }

    /**
     * @param request family event published on the create or update topic
     * @return context when the event is a workflow transition with at least one recipient
     */
    public Optional<NotificationContext> from(FamilyRequest request) {
        if (request == null || request.getFamily() == null) {
            return Optional.empty();
        }
        Family family = request.getFamily();
        Workflow workflow = family.getWorkflow();
        if (workflow == null || StringUtils.isBlank(workflow.getAction())) {
            return Optional.empty();
        }

        String action = workflow.getAction().trim().toUpperCase(Locale.ROOT);
        String status = resolveStatus(family, action);
        List<NotificationRecipient> recipients = recipients(family, request.getRequestInfo());
        if (recipients.isEmpty()) {
            log.info("[FAMILY-NOTIFICATION] No reachable members for family {}", family.getFamilyId());
            return Optional.empty();
        }

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("APPLICATION_NUMBER", StringUtils.defaultString(family.getApplicationNo()));
        placeholders.put("FAMILY_ID", StringUtils.defaultString(family.getFamilyId()));
        placeholders.put("STATUS", status);
        placeholders.put("ACTION", action);
        placeholders.put("TENANT", StringUtils.defaultString(family.getTenantId()));
        placeholders.put("PORTAL_LINK", StringUtils.defaultString(settings.getUiHost()));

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

    private String resolveStatus(Family family, String action) {
        if (StringUtils.isNotBlank(family.getApplicationStatus())) {
            return family.getApplicationStatus().trim().toUpperCase(Locale.ROOT);
        }
        if (FamilyConstants.ACTION_APPLY.equals(action)) {
            return "PENDING_FOR_APPROVAL";
        }
        if (FamilyConstants.ACTION_APPROVE.equals(action)) {
            return "APPROVED";
        }
        if (FamilyConstants.ACTION_REJECT.equals(action)) {
            return "REJECTED";
        }
        return action;
    }

    private List<NotificationRecipient> recipients(Family family, RequestInfo requestInfo) {
        List<NotificationRecipient> recipients = new ArrayList<>();
        if (family.getMembers() == null) {
            return recipients;
        }
        for (FamilyMember member : family.getMembers()) {
            if (member == null || Boolean.FALSE.equals(member.getActive())) {
                continue;
            }
            if (StringUtils.isBlank(member.getUserUuid()) && StringUtils.isBlank(member.getMobileNumber())) {
                continue;
            }
            String name = StringUtils.defaultIfBlank(member.getName(), family.getHeadName());
            recipients.add(NotificationRecipient.builder()
                    .userUuid(member.getUserUuid())
                    .name(name)
                    .mobileNumber(member.getMobileNumber())
                    .build());
        }
        return enrich(recipients, requestInfo);
    }

    private List<NotificationRecipient> enrich(List<NotificationRecipient> recipients, RequestInfo requestInfo) {
        List<String> uuids = recipients.stream()
                .map(NotificationRecipient::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (uuids.isEmpty() || userClient == null) {
            return recipients;
        }
        Map<String, CitizenProfile> profiles;
        try {
            profiles = userClient.searchUsersByUuids(uuids, requestInfo);
        } catch (Exception ex) {
            log.warn("[FAMILY-NOTIFICATION] Citizen lookup failed, using details already on the family event: {}",
                    ex.getMessage());
            return recipients;
        }
        if (profiles == null || profiles.isEmpty()) {
            return recipients;
        }
        List<NotificationRecipient> enriched = new ArrayList<>();
        for (NotificationRecipient recipient : recipients) {
            CitizenProfile profile = profiles.get(recipient.getUserUuid());
            if (profile == null) {
                enriched.add(recipient);
                continue;
            }
            enriched.add(NotificationRecipient.builder()
                    .userUuid(recipient.getUserUuid())
                    .name(StringUtils.defaultIfBlank(recipient.getName(), profile.getName()))
                    .mobileNumber(StringUtils.defaultIfBlank(recipient.getMobileNumber(), profile.getMobileNumber()))
                    .emailId(profile.getEmailId())
                    .build());
        }
        return enriched;
    }
}
