package org.egov.garbageservice.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.kafka.Producer;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.util.NotificationUtil;
import org.egov.garbageservice.web.models.garbage.ApplicantDetail;
import org.egov.garbageservice.web.models.garbage.GarbageApplication;
import org.egov.garbageservice.web.models.garbage.GarbageRequest;
import org.egov.garbageservice.web.models.notification.SMSRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Sends SMS notifications for garbage application lifecycle events.
 * Message text comes only from localization (locale from RequestInfo.msgId).
 */
@Service
@Slf4j
public class NotificationService {

    private final Producer producer;
    private final GarbageServiceConfig config;
    private final NotificationUtil notificationUtil;

    public NotificationService(Producer producer, GarbageServiceConfig config, NotificationUtil notificationUtil) {
        this.producer = producer;
        this.config = config;
        this.notificationUtil = notificationUtil;
    }

    /**
     * Sends SMS notifications when applications are submitted.
     */
    public void processApplyNotification(GarbageRequest request) {
        if (request == null || request.getGarbageApplications() == null) {
            return;
        }
        RequestInfo requestInfo = request.getRequestInfo();
        String localizationMessages = null;

        for (GarbageApplication app : request.getGarbageApplications()) {
            try {
                ApplicantDetail owner = !CollectionUtils.isEmpty(app.getApplicantDetails())
                        ? app.getApplicantDetails().get(0)
                        : null;
                String mobileNumber = owner != null ? owner.getMobileNumber() : null;
                if (StringUtils.isBlank(mobileNumber)) {
                    continue;
                }

                if (localizationMessages == null) {
                    localizationMessages = notificationUtil.getLocalizationMessages(app.getTenantId(), requestInfo);
                }

                String name = owner != null && StringUtils.isNotBlank(owner.getApplicantName())
                        ? owner.getApplicantName()
                        : "";
                String appNo = app.getApplicationNo() != null ? app.getApplicationNo() : "";
                String propId = app.getPropertyId() != null ? app.getPropertyId() : "";
                boolean isOwner = Boolean.TRUE.equals(app.getIsOwner());
                String code = isOwner ? GrbgConstants.NOTIF_APPLY_OWNER : GrbgConstants.NOTIF_APPLY_TENANT;

                Map<String, String> values = new HashMap<>();
                values.put(GrbgConstants.PH_OWNER_NAME, name);
                values.put(GrbgConstants.PH_APP_NO, appNo);
                values.put(GrbgConstants.PH_PROPERTY_ID, propId);

                String message = buildMessage(code, localizationMessages, values);
                if (StringUtils.isBlank(message)) {
                    log.warn("No localization message for {} locale={}, skipping APPLY SMS for {}",
                            code, notificationUtil.resolveLocale(requestInfo), appNo);
                    continue;
                }
                dispatchSms(mobileNumber, message, appNo, "APPLY");
            } catch (Exception e) {
                log.error("Failed to send APPLY notification for app {}: {}", app.getApplicationNo(), e.getMessage());
            }
        }
    }

    /**
     * Sends SMS notifications upon application approval.
     */
    public void processApprovalNotification(GarbageApplication app, RequestInfo requestInfo) {
        ApplicantDetail owner = app != null && !CollectionUtils.isEmpty(app.getApplicantDetails())
                ? app.getApplicantDetails().get(0)
                : null;
        String mobileNumber = owner != null ? owner.getMobileNumber() : null;
        if (app == null || StringUtils.isBlank(mobileNumber)) {
            return;
        }
        try {
            String localizationMessages = notificationUtil.getLocalizationMessages(app.getTenantId(), requestInfo);
            Map<String, String> values = new HashMap<>();
            values.put(GrbgConstants.PH_APP_NO, app.getApplicationNo() != null ? app.getApplicationNo() : "");
            String message = buildMessage(GrbgConstants.NOTIF_APPROVE, localizationMessages, values);
            if (StringUtils.isBlank(message)) {
                log.warn("No localization message for {}, skipping APPROVAL SMS for {}",
                        GrbgConstants.NOTIF_APPROVE, app.getApplicationNo());
                return;
            }
            dispatchSms(mobileNumber, message, app.getApplicationNo(), "APPROVAL");
        } catch (Exception e) {
            log.error("Failed to send APPROVE notification: {}", e.getMessage());
        }
    }

    /**
     * Sends SMS notifications for service disconnection.
     */
    public void processDisconnectNotification(GarbageApplication app, LocalDate effectiveDate, RequestInfo requestInfo) {
        ApplicantDetail owner = app != null && !CollectionUtils.isEmpty(app.getApplicantDetails())
                ? app.getApplicantDetails().get(0)
                : null;
        String mobileNumber = owner != null ? owner.getMobileNumber() : null;
        if (app == null || StringUtils.isBlank(mobileNumber)) {
            return;
        }
        try {
            String dateStr = effectiveDate != null ? effectiveDate.format(DateTimeFormatter.ISO_LOCAL_DATE) : "";
            String localizationMessages = notificationUtil.getLocalizationMessages(app.getTenantId(), requestInfo);
            Map<String, String> values = new HashMap<>();
            values.put(GrbgConstants.PH_PROPERTY_ID, app.getPropertyId() != null ? app.getPropertyId() : "");
            values.put(GrbgConstants.PH_DATE, dateStr);
            String message = buildMessage(GrbgConstants.NOTIF_DISCONNECT, localizationMessages, values);
            if (StringUtils.isBlank(message)) {
                log.warn("No localization message for {}, skipping DISCONNECT SMS for {}",
                        GrbgConstants.NOTIF_DISCONNECT, app.getApplicationNo());
                return;
            }
            dispatchSms(mobileNumber, message, app.getApplicationNo(), "DISCONNECT");
        } catch (Exception e) {
            log.error("Failed to send DISCONNECT notification: {}", e.getMessage());
        }
    }

    /**
     * Sends SMS notifications for service reconnection.
     */
    public void processReconnectNotification(GarbageApplication app, RequestInfo requestInfo) {
        ApplicantDetail owner = app != null && !CollectionUtils.isEmpty(app.getApplicantDetails())
                ? app.getApplicantDetails().get(0)
                : null;
        String mobileNumber = owner != null ? owner.getMobileNumber() : null;
        if (app == null || StringUtils.isBlank(mobileNumber)) {
            return;
        }
        try {
            String localizationMessages = notificationUtil.getLocalizationMessages(app.getTenantId(), requestInfo);
            Map<String, String> values = new HashMap<>();
            values.put(GrbgConstants.PH_PROPERTY_ID, app.getPropertyId() != null ? app.getPropertyId() : "");
            String message = buildMessage(GrbgConstants.NOTIF_RECONNECT, localizationMessages, values);
            if (StringUtils.isBlank(message)) {
                log.warn("No localization message for {}, skipping RECONNECT SMS for {}",
                        GrbgConstants.NOTIF_RECONNECT, app.getApplicationNo());
                return;
            }
            dispatchSms(mobileNumber, message, app.getApplicationNo(), "RECONNECT");
        } catch (Exception e) {
            log.error("Failed to send RECONNECT notification: {}", e.getMessage());
        }
    }

    /**
     * Sends SMS notifications for monthly bill generation.
     */
    public void processBillGeneratedNotification(GarbageApplication app, BigDecimal amount, String month,
                                                 RequestInfo requestInfo) {
        ApplicantDetail owner = app != null && !CollectionUtils.isEmpty(app.getApplicantDetails())
                ? app.getApplicantDetails().get(0)
                : null;
        String mobileNumber = owner != null ? owner.getMobileNumber() : null;
        if (app == null || StringUtils.isBlank(mobileNumber)) {
            return;
        }
        try {
            String amountStr = amount != null ? amount.toPlainString() : "";
            String localizationMessages = notificationUtil.getLocalizationMessages(app.getTenantId(), requestInfo);
            Map<String, String> values = new HashMap<>();
            values.put(GrbgConstants.PH_MONTH, month != null ? month : "");
            values.put(GrbgConstants.PH_AMOUNT, amountStr);
            values.put(GrbgConstants.PH_APP_NO, app.getApplicationNo() != null ? app.getApplicationNo() : "");
            String message = buildMessage(GrbgConstants.NOTIF_BILL, localizationMessages, values);
            if (StringUtils.isBlank(message)) {
                log.warn("No localization message for {}, skipping BILL_GENERATED SMS for {}",
                        GrbgConstants.NOTIF_BILL, app.getApplicationNo());
                return;
            }
            dispatchSms(mobileNumber, message, app.getApplicationNo(), "BILL_GENERATED");
        } catch (Exception e) {
            log.error("Failed to send BILL_GENERATED notification: {}", e.getMessage());
        }
    }

    private String buildMessage(String code, String localizationMessages, Map<String, String> values) {
        String template = notificationUtil.getMessageTemplate(code, localizationMessages);
        if (StringUtils.isBlank(template)) {
            return null;
        }
        return notificationUtil.replacePlaceholders(template, values);
    }

    private void dispatchSms(String mobileNumber, String message, String appNo, String event) {
        SMSRequest smsRequest = SMSRequest.builder()
                .mobileNumber(mobileNumber)
                .message(message)
                .category(GrbgConstants.NOTIFICATION_CATEGORY_TRANSACTION)
                .build();
        producer.push(config.getNotificationSmsTopic(), smsRequest);
        log.info("Dispatched {} SMS for application {}", event, appNo);
    }
}
