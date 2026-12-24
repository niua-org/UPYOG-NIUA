package org.egov.access.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * ActionValidation for the access-control (org.egov.access.domain.model).
 */
@Getter
@Builder
@AllArgsConstructor
public class ActionValidation {
    private boolean allowed;
}
