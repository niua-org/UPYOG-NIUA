package org.upyog.family.notification.payload;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Payload consumed by {@code egov.core.notification.sms}.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SmsNotice {

    private String mobileNumber;
    private String message;
}
