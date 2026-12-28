package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.egov.common.contract.request.RequestInfo;

/**
 * Envelope consumed by {@code egov.core.notification.email}.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailNotice {

    private RequestInfo requestInfo;
    private EmailMessage email;
}
