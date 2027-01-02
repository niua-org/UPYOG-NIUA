package org.egov.nationaldashboardingest.repository;

import java.util.Map;
import java.util.Optional;

import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Repository
@Slf4j
@RequiredArgsConstructor
public class ServiceRequestRepository {

    private final RestTemplate restTemplate;
    private final ObjectMapper mapper;

    public Optional<Object> fetchResult(StringBuilder uri, Object request) {
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        log.info("URI: {}", uri);
        try {
            log.info("Request: {}", mapper.writeValueAsString(request));
            Object response = restTemplate.postForObject(uri.toString(), request, Map.class);
            return Optional.ofNullable(response);
        } catch (HttpClientErrorException e) {
            log.error("External Service threw an Exception: ", e);
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("Exception while fetching from external service: ", e);
            throw new CustomException("REST_CALL_EXCEPTION : " + uri, e.getMessage());
        }
    }
}