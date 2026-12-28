package org.upyog.rs.repository;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Generic HTTP repository for invoking external UPYOG/DIGIT microservices via {@link RestTemplate}.
 */
@Repository
@Slf4j
public class ServiceRequestRepository {

    private final ObjectMapper mapper;

    private final RestTemplate restTemplate;


    /**
     * Constructs a {@link ServiceRequestRepository}.
     *
     * @param mapper       Jackson object mapper
     * @param restTemplate REST client for outbound HTTP POST calls
     */
    @Autowired
    public ServiceRequestRepository(ObjectMapper mapper, RestTemplate restTemplate) {
        this.mapper = mapper;
        this.restTemplate = restTemplate;
    }


    /**
     * Executes an HTTP POST request against an external service and returns the parsed response map.
     *
     * @param uri     target service endpoint URI
     * @param request request payload
     * @return deserialized response object, or {@code null} if an unexpected error occurs
     * @throws ServiceCallException if the downstream service returns an HTTP 4xx error
     */
    public Object fetchResult(StringBuilder uri, Object request) {
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        Object response = null;
        try {
            log.info("request info : {} and uri : {}", request, uri);
            response = restTemplate.postForObject(uri.toString(), request, Map.class);
            log.info("response info : "+ response);
        }catch(HttpClientErrorException e) {
            log.error("External Service threw an Exception: ",e);
            throw new ServiceCallException(e.getResponseBodyAsString());
        }catch(Exception e) {
            log.error("Exception while fetching from searcher: ",e);
        }

        return response;
    }
    
}