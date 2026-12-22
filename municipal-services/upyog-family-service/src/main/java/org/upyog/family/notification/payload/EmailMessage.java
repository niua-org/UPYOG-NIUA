package org.upyog.family.notification.payload;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Set;

/**
 * Email body consumed by {@code egov.core.notification.email}.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailMessage {

    private Set<String> emailTo;
    private String subject;
    private String body;

    @JsonProperty("isHTML")
    private boolean html;
}
