package org.egov.garbageservice.web.models.billing;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.common.contract.request.RequestInfo;

import java.util.List;

/**
 * Request sent to the billing service to create or update demands.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DemandRequest {

    private RequestInfo requestInfo;
    private List<Demand> demands;
}