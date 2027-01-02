package upyog.repository;

import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import upyog.config.ServiceConstants;

import java.util.Map;

/**
 * Repository for executing synchronous HTTP POST calls to external UPYOG/eGov services.
 */
@Repository
@Slf4j
public class ServiceRequestRepository {

    private final RestTemplate restTemplate;

    /**
     * Constructs a {@link ServiceRequestRepository} with the given REST template.
     *
     * @param restTemplate the Spring REST template for HTTP calls
     */
    public ServiceRequestRepository(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * Executes an HTTP POST request to the given URI and returns the response as a {@link Map}.
     *
     * @param uri     the target service URI
     * @param request the request payload
     * @return the response body as a {@link Map}
     * @throws ServiceCallException if the target service returns an HTTP 4xx or 5xx error
     * @throws CustomException      if a connection, serialization, or unexpected client error occurs
     */
    public Object fetchResult(StringBuilder uri, Object request) {
        return fetchResult(uri, request, Map.class);
    }

    /**
     * Executes an HTTP POST request to the given URI and deserializes the response into {@code responseType}.
     *
     * @param uri          the target service URI
     * @param request      the request payload
     * @param responseType the expected response class
     * @param <T>          the response type
     * @return the deserialized response body
     * @throws ServiceCallException if the target service returns an HTTP 4xx or 5xx error
     * @throws CustomException      if a connection, serialization, or unexpected client error occurs
     */
    public <T> T fetchResult(StringBuilder uri, Object request, Class<T> responseType) {
        try {
            return restTemplate.postForObject(uri.toString(), request, responseType);
        } catch (HttpStatusCodeException e) {
            log.error("HTTP error while calling {}: status={}", uri, e.getStatusCode());
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("Exception while fetching from {}: {}", uri, e.getMessage());
            throw new CustomException(ServiceConstants.EXTERNAL_SERVICE_ERROR,
                    "Failed to call external service: " + e.getMessage());
        }
    }
}
