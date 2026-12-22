package org.upyog.tp.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Repository for executing synchronous HTTP POST calls to external UPYOG/eGov services
 * (such as {@code egov-user}, {@code egov-enc-service}, {@code egov-mdms-service}, and {@code billing-service}).
 */
@Repository
@Slf4j
public class ServiceRequestRepository {

    private final ObjectMapper mapper;

    private final RestTemplate restTemplate;

    /**
     * Constructs a {@link ServiceRequestRepository} with the given mapper and REST template.
     *
     * @param mapper       the Jackson object mapper
     * @param restTemplate the Spring REST template for HTTP calls
     */
    public ServiceRequestRepository(ObjectMapper mapper, RestTemplate restTemplate) {
        this.mapper = mapper;
        this.restTemplate = restTemplate;
    }


    /**
     * Executes an HTTP POST request to the given URI and returns the deserialized response.
     *
     * @param uri     the target service URI
     * @param request the request payload
     * @return the response body as a {@link Map} (or {@code null} on non-HTTP errors)
     * @throws ServiceCallException if the target service returns an HTTP 4xx error
     */
    public Object fetchResult(StringBuilder uri, Object request) {
        return fetchResult(uri, request, Map.class);
    }

    public <T> T fetchResult(StringBuilder uri, Object request, Class<T> responseType) {
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        T response = null;
        try {
            response = restTemplate.postForObject(uri.toString(), request, responseType);
        }catch(HttpClientErrorException e) {
            throw new ServiceCallException(e.getResponseBodyAsString());
        }catch(Exception e) {
            log.error("Exception while fetching from searcher: ",e);
        }

        return response;
    }

}