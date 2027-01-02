package org.upyog.cdwm.repository;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Generic HTTP client repository for invoking external eGov/UPYOG microservices via POST.
 */
@Repository
@Slf4j
public class ServiceRequestRepository {

    private ObjectMapper mapper;

    private RestTemplate restTemplate;


	/**
	 * Constructs a {@link ServiceRequestRepository} with the given Jackson mapper and REST client.
	 *
	 * @param mapper Jackson {@link ObjectMapper}
	 * @param restTemplate Spring {@link RestTemplate}
	 */
	@Autowired
	public ServiceRequestRepository(ObjectMapper mapper, RestTemplate restTemplate) {
		this.mapper = mapper;
		this.restTemplate = restTemplate;
	}


    /**
     * Executes a POST request to the target URI with the given request payload.
     *
     * @param uri target service endpoint URI
     * @param request request body object
     * @return deserialized {@link Map} response, or {@code null} on non-HTTP errors
     * @throws ServiceCallException if the downstream service returns an HTTP 4xx error
     */
    public Object fetchResult(StringBuilder uri, Object request) {
        try {
            return restTemplate.postForObject(uri.toString(), request, Map.class);
        } catch (HttpStatusCodeException e) {
            log.error("External Service threw an HTTP error: {}", e.getStatusCode());
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("Exception while fetching from external service: {}", e.getMessage());
            throw new CustomException("EXTERNAL_SERVICE_ERROR", "Error calling external service");
        }
    }

    /**
     * Executes a POST request to the target URI expecting a JSON array response.
     *
     * @param uri target service endpoint URI
     * @param request request body object
     * @return deserialized {@link java.util.List} response, or {@code null} on non-HTTP errors
     * @throws ServiceCallException if the downstream service returns an HTTP 4xx error
     */
    public Object fetchResultList(StringBuilder uri, Object request) {
        try {
            return restTemplate.postForObject(uri.toString(), request, java.util.List.class);
        } catch (HttpStatusCodeException e) {
            log.error("External Service threw an HTTP error: {}", e.getStatusCode());
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("Exception while fetching list from external service: {}", e.getMessage());
            throw new CustomException("EXTERNAL_SERVICE_ERROR", "Error calling external service");
        }
    }
}