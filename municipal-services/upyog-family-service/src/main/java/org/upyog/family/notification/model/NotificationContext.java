package org.upyog.family.notification.model;

import lombok.Builder;
import lombok.Getter;
import org.egov.common.contract.request.RequestInfo;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Service-neutral description of one workflow transition that should be announced.
 *
 * <p>A domain mapper (family, or a later service) fills this object. The orchestrator,
 * channel policy, template source, and channels do not depend on the domain type.</p>
 */
@Getter
@Builder
public class NotificationContext {

    private final RequestInfo requestInfo;
    private final String tenantId;
    /**
     * Value matched against {@code Channel.channelList.module}.
     */
    private final String moduleCode;
    private final String businessService;
    private final String action;
    private final String applicationStatus;
    private final String applicationNumber;
    private final String referenceId;
    private final Map<String, String> placeholders;
    private final List<NotificationRecipient> recipients;
    private final String eventName;
    private final String eventPostedBy;

    /**
     * @return shared placeholder map; never {@code null}
     */
    public Map<String, String> getPlaceholders() {
        return placeholders == null ? Collections.emptyMap() : placeholders;
    }

    /**
     * @return notification recipients; never {@code null}
     */
    public List<NotificationRecipient> getRecipients() {
        return recipients == null ? Collections.emptyList() : recipients;
    }
}