package org.upyog.family.persistence.repository;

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
 * Repository responsible for executing HTTP requests to external microservices.
 */
@Repository
@Slf4j
public class ServiceRequestRepository {

    private final ObjectMapper mapper;
    private final RestTemplate restTemplate;

    /**
     * Constructs a new {@code ServiceRequestRepository} with ObjectMapper and RestTemplate.
     *
     * @param mapper       Jackson object mapper
     * @param restTemplate Spring REST template
     */
    @Autowired
    public ServiceRequestRepository(ObjectMapper mapper, RestTemplate restTemplate) {
        this.mapper = mapper != null ? mapper : new ObjectMapper();
        this.restTemplate = restTemplate;
        this.mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
    }

    /**
     * Dispatches an HTTP POST request to the specified URI with the provided request payload.
     *
     * @param uri     Target endpoint URI
     * @param request Request payload object
     * @return Response body as a Map
     * @throws ServiceCallException if an HTTP or connection error occurs
     */
    public Object fetchResult(StringBuilder uri, Object request) {
        return fetchResult(uri != null ? uri.toString() : null, request, Map.class);
    }

    /**
     * Dispatches an HTTP POST request to the specified URI and returns the response as a Map.
     *
     * @param uri     Target endpoint URI
     * @param request Request payload or {@link org.springframework.http.HttpEntity}
     * @return Response body as a Map
     * @throws ServiceCallException if an HTTP or connection error occurs
     */
    public Object fetchResult(String uri, Object request) {
        return fetchResult(uri, request, Map.class);
    }

    /**
     * Dispatches an HTTP POST request to the specified URI and deserializes the response into {@code responseType}.
     *
     * @param uri          Target endpoint URI
     * @param request      Request payload or {@link org.springframework.http.HttpEntity}
     * @param responseType Expected response class
     * @param <T>          Response type
     * @return Deserialized response body
     * @throws ServiceCallException if an HTTP or connection error occurs
     */
    public <T> T fetchResult(String uri, Object request, Class<T> responseType) {
        try {
            return restTemplate.postForObject(uri, request, responseType);
        } catch (HttpClientErrorException e) {
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("[UPYOG-FAMILY-SERVICE] Exception while fetching from external service: ", e);
            throw new ServiceCallException(e.getMessage());
        }
    }

    /**
     * Dispatches an HTTP GET request to the specified URI and deserializes the response into {@code responseType}.
     *
     * @param uri          Target endpoint URI
     * @param responseType Expected response class
     * @param <T>          Response type
     * @return Deserialized response body
     * @throws ServiceCallException if an HTTP or connection error occurs
     */
    public <T> T getResult(String uri, Class<T> responseType) {
        try {
            return restTemplate.getForObject(uri, responseType);
        } catch (HttpClientErrorException e) {
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("[UPYOG-FAMILY-SERVICE] Exception while GET fetching from external service: ", e);
            throw new ServiceCallException(e.getMessage());
        }
    }
}
