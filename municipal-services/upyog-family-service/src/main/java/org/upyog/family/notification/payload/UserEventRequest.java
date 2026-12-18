package org.upyog.family.notification.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.egov.common.contract.request.RequestInfo;

import java.util.List;

/**
 * Envelope published to {@code persist-user-events-async}.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEventRequest {

    @JsonProperty("RequestInfo")
    private RequestInfo requestInfo;

    private List<UserEvent> events;
}
