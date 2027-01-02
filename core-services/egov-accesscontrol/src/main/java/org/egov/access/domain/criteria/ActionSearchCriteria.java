package org.egov.access.domain.criteria;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

/**
 * ActionSearchCriteria for the access-control (org.egov.access.domain.criteria).
 */
@AllArgsConstructor
@Builder
@Getter
@EqualsAndHashCode
public class ActionSearchCriteria {
    private List<String> roleCodes;
    private List<Long> featureIds;
    private String tenantId;
}
