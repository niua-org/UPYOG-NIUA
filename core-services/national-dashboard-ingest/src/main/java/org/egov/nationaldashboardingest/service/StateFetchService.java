package org.egov.nationaldashboardingest.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class StateFetchService {

    private final IngestValidator ingestValidator;

    public Map<String, Map<String, Object>> stateList(RequestInfo requestInfo) {
        return ingestValidator.stateListMDMS(requestInfo);
    }
}