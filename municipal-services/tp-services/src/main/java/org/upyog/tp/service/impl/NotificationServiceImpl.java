package org.upyog.tp.service.impl;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.service.NotificationService;
import org.upyog.tp.service.UserIdentityResolutionService;
import org.upyog.tp.util.NotificationUtil;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.events.Event;
import org.upyog.tp.web.models.events.EventRequest;
import org.upyog.tp.web.models.events.Recepient;
import org.upyog.tp.web.models.events.Source;
import org.upyog.tp.web.models.notification.EmailRequest;
import org.upyog.tp.web.models.notification.SMSRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.user.User;

import lombok.extern.slf4j.Slf4j;

/**
 * Default implementation of {@link NotificationService} that resolves applicant contact details
 * when needed and dispatches event, SMS, and email notifications.
 */
@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    private final TreePruningConfiguration config;
    private final NotificationUtil util;
    private final UserIdentityResolutionService userIdentityResolutionService;

    /**
     * Constructs a {@link NotificationServiceImpl} with configuration, notification utility,
     * and user identity resolution service.
     *
     * @param config                        the tree pruning configuration
     * @param util                          the notification utility
     * @param userIdentityResolutionService the user identity resolution service
     */
    public NotificationServiceImpl(TreePruningConfiguration config, NotificationUtil util,
                                   UserIdentityResolutionService userIdentityResolutionService) {
        this.config = config;
        this.util = util;
        this.userIdentityResolutionService = userIdentityResolutionService;
    }

    /**
     * Processes a booking request and sends notifications based on the application status.
     *
     * @param request The booking request object, which can be either a {@link TreePruningBookingRequest}
     * @param status  The application status associated with the booking request.
     * @throws IllegalArgumentException If the request type is not supported.
     */

    public void process(Object request, String status) {
        String tenantId;
        RequestInfo requestInfo;
        Map<String, String> messageMap;

        if (request instanceof TreePruningBookingRequest treePruningRequest) {
            TreePruningBookingDetail detail = treePruningRequest.getTreePruningBookingDetail();
            resolveApplicantDetailFromUuidIfMissing(treePruningRequest.getRequestInfo(), detail);
            tenantId = detail.getTenantId();
            requestInfo = treePruningRequest.getRequestInfo();
            String localizationMessages = util.getLocalizationMessages(tenantId, requestInfo);
            messageMap = util.getCustomizedMsg(requestInfo, detail, localizationMessages);
        } else {
            throw new IllegalArgumentException("Unsupported request type: " + request.getClass().getSimpleName());
        }

        EventRequest eventRequest = getEventsForRS(request, messageMap);
        log.info("Prepared event notification count={}",
                eventRequest != null && eventRequest.getEvents() != null ? eventRequest.getEvents().size() : 0);

        Set<String> mobileNumbers = new HashSet<>(util.fetchUserUUIDs(new HashSet<>(), requestInfo, tenantId).keySet());
        List<String> configuredChannelNames = util.fetchChannelList(new RequestInfo(), tenantId.split("\\.")[0], config.getModuleName(), status);

        if (eventRequest != null) {
            util.sendEventNotification(eventRequest);
        }

        if (isNotificationEnabled(config.getIsSMSNotificationEnabled(), configuredChannelNames, TreePruningConstants.CHANNEL_NAME_SMS)) {
            List<SMSRequest> smsRequests = new LinkedList<>();
            util.enrichSMSRequest(request, smsRequests);
            if (!CollectionUtils.isEmpty(smsRequests)) {
                util.sendSMS(smsRequests);
            }
        }

        if (isNotificationEnabled(config.getIsEmailNotificationEnabled(), configuredChannelNames, TreePruningConstants.CHANNEL_NAME_EMAIL)) {
            Map<String, String> mapOfPhnoAndEmail = util.fetchUserEmailIds(mobileNumbers, requestInfo, tenantId);
            List<EmailRequest> emailRequests = util.createEmailRequest(requestInfo, messageMap.get(TreePruningConstants.MESSAGE_TEXT), mapOfPhnoAndEmail);
            util.sendEmail(emailRequests);
        }
    }



    /**
     * Generates an event request for notification purposes.
     *
     * @param request    The booking request object (
     *                   {@link TreePruningBookingRequest}).
     * @param messageMap The message content map for the notification.
     * @return An {@link EventRequest} object containing event details, or null if
     *         an error occurs.
     */

    private EventRequest getEventsForRS(Object request, Map<String, String> messageMap) {
        List<Event> events = new ArrayList<>();
        String tenantId;
        String mobileNumber;
        RequestInfo requestInfo;

        if (request instanceof TreePruningBookingRequest tankerRequest) {
            TreePruningBookingDetail detail = tankerRequest.getTreePruningBookingDetail();
            if (detail.getApplicantDetail() == null
                    || StringUtils.isBlank(detail.getApplicantDetail().getMobileNumber())) {
                return null;
            }
            tenantId = detail.getTenantId();
            mobileNumber = detail.getApplicantDetail().getMobileNumber();
            requestInfo = tankerRequest.getRequestInfo();
        } else {
            log.error("Unsupported request type: " + request.getClass().getName());
            return null;
        }

        List<String> toUsers = new ArrayList<>();
        Map<String, String> mapOfPhoneNoAndUUIDs = util.fetchUserUUIDs(mobileNumber, requestInfo, tenantId);

        if (CollectionUtils.isEmpty(mapOfPhoneNoAndUUIDs.keySet())) {
            log.info("UUID search failed!");
        }

        toUsers.add(mapOfPhoneNoAndUUIDs.get(mobileNumber));
        String message = messageMap.get(NotificationUtil.MESSAGE_TEXT);
        Recepient recepient = Recepient.builder().toUsers(toUsers).toRoles(null).build();
        log.debug("Prepared event notification for tenant={} with recipientCount={}", tenantId, toUsers.size());

        events.add(Event.builder().tenantId(tenantId).description(message)
                .eventType(TreePruningConstants.USREVENTS_EVENT_TYPE)
                .name(TreePruningConstants.USREVENTS_EVENT_NAME)
                .postedBy(TreePruningConstants.USREVENTS_EVENT_POSTEDBY).source(Source.WEBAPP).recepient(recepient)
                .actions(null).eventDetails(null).build());

        return CollectionUtils.isEmpty(events) ? null
                : EventRequest.builder().requestInfo(requestInfo).events(events).build();
    }



    private void resolveApplicantDetailFromUuidIfMissing(RequestInfo requestInfo, TreePruningBookingDetail detail) {
        if (detail == null || StringUtils.isBlank(detail.getApplicantUuid())) {
            return;
        }
        ApplicantDetail existing = detail.getApplicantDetail();
        if (existing != null && StringUtils.isNotBlank(existing.getMobileNumber())) {
            return;
        }
        try {
            Map<String, User> users = userIdentityResolutionService.fetchUsersMap(
                    requestInfo, Collections.singletonList(detail.getApplicantUuid()));
            User user = users.get(detail.getApplicantUuid());
            if (user != null) {
                if (existing == null) {
                    detail.setApplicantDetail(ApplicantDetail.builder()
                            .name(user.getName())
                            .mobileNumber(user.getMobileNumber())
                            .emailId(user.getEmailId())
                            .bookingId(detail.getBookingId())
                            .build());
                } else {
                    if (StringUtils.isBlank(existing.getName())) {
                        existing.setName(user.getName());
                    }
                    if (StringUtils.isBlank(existing.getMobileNumber())) {
                        existing.setMobileNumber(user.getMobileNumber());
                    }
                    if (StringUtils.isBlank(existing.getEmailId())) {
                        existing.setEmailId(user.getEmailId());
                    }
                    if (StringUtils.isBlank(existing.getBookingId())) {
                        existing.setBookingId(detail.getBookingId());
                    }
                }
            }
        } catch (Exception e) {
            // Do not fail notification consumption when egov-user is temporarily unavailable
            log.warn("Failed to resolve applicant contact details for booking {}: {}",
                    detail.getBookingId(), e.getMessage());
        }
    }

    /**
     * Checks if a specific notification type is enabled.
     *
     * @param isEnabled        the flag indicating if the notification type is enabled
     * @param channels         the list of configured channels
     * @param notificationType the notification type to check
     * @return true if the notification is enabled, false otherwise
     */
    private boolean isNotificationEnabled(Boolean isEnabled, List<String> channels, String notificationType) {
        return Boolean.TRUE.equals(isEnabled) && channels.contains(notificationType);
    }

}
