package org.upyog.tp.util;

import java.util.ArrayList;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.ServiceRequestRepository;

import com.fasterxml.jackson.databind.ObjectMapper;

import digit.models.coremodels.IdGenerationRequest;
import digit.models.coremodels.IdGenerationResponse;
import digit.models.coremodels.IdRequest;
import digit.models.coremodels.IdResponse;

/**
 * Utility for generating unique booking IDs via {@code egov-idgen}.
 */
@Component
public class IdgenUtil {

    @Value("${egov.idgen.host}")
    private String idGenHost;

    @Value("${egov.idgen.path}")
    private String idGenPath;

    private final ObjectMapper mapper;
    private final ServiceRequestRepository restRepo;

    /**
     * Constructs an {@link IdgenUtil} with the given mapper and service request repository.
     *
     * @param mapper   the Jackson object mapper
     * @param restRepo the HTTP service request repository
     */
    public IdgenUtil(ObjectMapper mapper, ServiceRequestRepository restRepo) {
        this.mapper = mapper;
        this.restRepo = restRepo;
    }

    /**
     * Generates a list of formatted IDs from {@code egov-idgen}.
     *
     * @param requestInfo the incoming request info
     * @param tenantId    the tenant ID
     * @param idName      the ID generator name
     * @param idformat    the ID format pattern
     * @param count       number of IDs to generate
     * @return list of generated IDs
     */
    public List<String> getIdList(RequestInfo requestInfo, String tenantId, String idName, String idformat, Integer count) {
        List<IdRequest> reqList = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            reqList.add(IdRequest.builder().idName(idName).format(idformat).tenantId(tenantId).build());
        }

        IdGenerationRequest request = IdGenerationRequest.builder().idRequests(reqList).requestInfo(requestInfo).build();
        StringBuilder uri = new StringBuilder(idGenHost).append(idGenPath);
        IdGenerationResponse response = mapper.convertValue(restRepo.fetchResult(uri, request), IdGenerationResponse.class);

        List<IdResponse> idResponses = response.getIdResponses();

        if (CollectionUtils.isEmpty(idResponses))
            throw new CustomException(TreePruningConstants.IDGEN_ERROR_SPACE, "No ids returned from idgen Service");

        return idResponses.stream().map(IdResponse::getId).toList();
    }
}
