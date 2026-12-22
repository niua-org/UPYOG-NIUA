package org.upyog.tp.validator;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ValidationException;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;


/**
 * Service for validating incoming requests using Java Bean Validation (JSR-303/JSR-380).
 * This service utilizes a `Validator` instance to check for constraint violations
 * in the provided request object. If any violations are found, a `ValidationException`
 * is thrown with a detailed message.
 * Key Features:
 * - Identifies fields that must not be null.
 * - Filters and formats the violation messages to exclude unnecessary prefixes.
 * - Constructs a meaningful error message to assist with debugging.
 */

@Service
public class ValidatorService {

    private final Validator validator;
    private final TreePruningConfiguration config;

    /**
     * Constructs a {@link ValidatorService} with the given JSR-303 validator and configuration.
     *
     * @param validator the bean validator
     * @param config    the tree pruning configuration
     */
    public ValidatorService(Validator validator, TreePruningConfiguration config) {
        this.validator = validator;
        this.config = config;
    }

    /**
     * Validates an incoming request using Bean Validation and user-profile reference rules.
     *
     * @param request the request object to validate
     * @param <T>     the request type
     */
    public <T> void validateRequest(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);

        if (!violations.isEmpty()) {
            // Extract field names, removing "treePruningBookingDetail."
            String nullFields = violations.stream()
                    .filter(violation -> violation.getMessage().contains("must not be null"))
                    .map(violation -> violation.getPropertyPath().toString().replace("treePruningBookingDetail.", ""))
                    .collect(Collectors.joining(", "));

            // Construct the error message
            String errorMessage = "Validation failed";
            if (!nullFields.isEmpty()) {
                errorMessage += "; following fields must not be null: " + nullFields;
            }

            throw new ValidationException(errorMessage);
        }

        if (request instanceof TreePruningBookingRequest bookingRequest
                && bookingRequest.getTreePruningBookingDetail() != null) {
            validateProfileReferences(bookingRequest.getTreePruningBookingDetail());
        }
    }

    private void validateProfileReferences(TreePruningBookingDetail detail) {
        if (!StringUtils.hasText(detail.getApplicantUuid()) && detail.getApplicantDetail() == null) {
            throw new ValidationException("Validation failed; either applicantUuid or applicantDetail must be provided");
        }
        if (!StringUtils.hasText(detail.getAddressDetailId()) && detail.getAddress() == null) {
            throw new ValidationException("Validation failed; either addressDetailId or address must be provided");
        }
    }
}
