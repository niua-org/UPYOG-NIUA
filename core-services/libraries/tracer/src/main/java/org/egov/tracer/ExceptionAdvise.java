package org.egov.tracer;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.http.filters.MultiReadRequestWrapper;
import org.egov.tracer.kafka.ErrorQueueProducer;
import org.egov.tracer.model.*;
import org.egov.tracer.model.Error;
import org.slf4j.MDC;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.ObjectUtils;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.egov.tracer.constants.TracerConstants.*;


@ControllerAdvice
@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@EnableConfigurationProperties({TracerProperties.class})
public class ExceptionAdvise {

    private static final Pattern JSON_MAPPING_FIELD_PATTERN = Pattern.compile("\\[\"([^\"]+)\"\\]");
    private static final Pattern JSON_MAPPING_TYPE_PATTERN = Pattern.compile(
            "Can not deserialize instance of [^ ]+ out of [^ ]+ token|instance of ([^ ]+)",
            Pattern.CASE_INSENSITIVE);

    @Value("${tracer.errors.provideExceptionInDetails:false}")
    private boolean provideExceptionInDetails;

    private final ErrorQueueProducer errorQueueProducer;
    private final TracerProperties tracerProperties;

    /**
     * @param errorQueueProducer publishes structured error payloads to Kafka when enabled
     * @param tracerProperties   tracer feature flags and error-publishing settings
     */
    public ExceptionAdvise(ErrorQueueProducer errorQueueProducer, TracerProperties tracerProperties) {
        this.errorQueueProducer = errorQueueProducer;
        this.tracerProperties = tracerProperties;
    }

    @ExceptionHandler(value = Exception.class)
    @ResponseBody
    public ResponseEntity<Object> exceptionHandler(HttpServletRequest request, Exception ex) {
        String contentType = request.getContentType();
        boolean isJsonContentType = contentType != null && contentType.toLowerCase().contains("application/json");
        log.error("Exception caught in tracer ", ex);
        String body = readRequestBody(request);

        ErrorRes errorRes = new ErrorRes();
        List<Error> errors = new ArrayList<>();

        try {
            Optional<ResponseEntity<Object>> earlyResponse = handleTypedException(
                    request, ex, body, errorRes, errors, isJsonContentType);
            if (earlyResponse.isPresent()) {
                return earlyResponse.get();
            }

            applyDefaultErrorIfNeeded(request, ex, errorRes);
            enrichErrorDescriptions(ex, errorRes);
            sendErrorMessage(body, ex, request.getRequestURL().toString(), errorRes, isJsonContentType);
        } catch (Exception tracerException) {
            log.error("Error in tracer", tracerException);
            errorRes.setErrors(new ArrayList<>(Collections.singletonList(
                    new Error("TracerException", "An unhandled exception occurred in tracer handler", null, null))));
        }
        return new ResponseEntity<>(errorRes, HttpStatus.BAD_REQUEST);
    }

    /**
     * Maps known exception types to {@link ErrorRes} entries or an early HTTP response.
     *
     * @return a response to return immediately, or empty when the caller should continue default handling
     */
    private Optional<ResponseEntity<Object>> handleTypedException(
            HttpServletRequest request,
            Exception ex,
            String body,
            ErrorRes errorRes,
            List<Error> errors,
            boolean isJsonContentType) {
        if (ex instanceof HttpMediaTypeNotSupportedException) {
            errorRes.setErrors(new ArrayList<>(Collections.singletonList(new Error(
                    "UnsupportedMediaType",
                    "An unsupported media Type was used - " + request.getContentType(),
                    null,
                    null))));
            return Optional.empty();
        }
        if (ex instanceof ResourceAccessException) {
            Error err = new Error();
            err.setCode("ResourceAccessError");
            err.setMessage("An error occurred while accessing a underlying resource");
            errors.add(err);
            errorRes.setErrors(errors);
            return Optional.empty();
        }
        if (ex instanceof HttpMessageNotReadableException httpMessageNotReadable) {
            populateJsonReadErrors(httpMessageNotReadable, errors);
            errorRes.setErrors(errors);
            return Optional.empty();
        }
        if (ex instanceof MethodArgumentNotValidException argumentNotValidException) {
            errorRes.setErrors(getBindingErrors(argumentNotValidException.getBindingResult(), errors));
            return Optional.empty();
        }
        if (ex instanceof CustomBindingResultExceprion customBindingResultExceprion) {
            errorRes.setErrors(getBindingErrors(customBindingResultExceprion.getBindingResult(), errors));
            return Optional.empty();
        }
        if (ex instanceof CustomException customException) {
            populateCustomErrors(customException, errors);
            errorRes.setErrors(errors);
            return Optional.empty();
        }
        if (ex instanceof ServiceCallException serviceCallException) {
            return handleServiceCallException(request, ex, body, errorRes, isJsonContentType, serviceCallException);
        }
        if (ex instanceof MissingServletRequestParameterException exception) {
            Error error = new Error();
            error.setCode("");
            error.setMessage(exception.getMessage());
            error.setParams(Collections.singletonList(exception.getParameterName()));
            errors.add(error);
            errorRes.setErrors(errors);
            return Optional.empty();
        }
        if (ex instanceof BindException bindException) {
            errorRes.setErrors(getBindingErrors(bindException.getBindingResult(), errors));
            return Optional.empty();
        }
        return Optional.empty();
    }

    /**
     * Forwards {@link ServiceCallException} errors to the client as the original downstream JSON body.
     */
    private Optional<ResponseEntity<Object>> handleServiceCallException(
            HttpServletRequest request,
            Exception ex,
            String body,
            ErrorRes errorRes,
            boolean isJsonContentType,
            ServiceCallException serviceCallException) {
        sendErrorMessage(body, ex, request.getRequestURL().toString(), errorRes, isJsonContentType);
        if (tracerProperties.isShouldPublishErrorDetailsFlag()) {
            prepareErrorDetailsAndInvokeExceptionHandler(request, ex);
        }
        DocumentContext documentContext = JsonPath.parse(serviceCallException.getError());
        LinkedHashMap<Object, Object> linkedHashMap = documentContext.json();
        return Optional.of(new ResponseEntity<>(linkedHashMap, HttpStatus.BAD_REQUEST));
    }

    /**
     * Converts Jackson JSON parse/mapping failures into tracer {@link Error} entries.
     */
    private void populateJsonReadErrors(HttpMessageNotReadableException ex, List<Error> errors) {
        Error err = new Error();
        String message = ex.getMessage();

        if (ex.getCause() instanceof JsonMappingException) {
            err.setCode("JsonMappingException");
            err.setMessage(resolveJsonMappingMessage(message));
        } else if (ex.getCause() instanceof JsonParseException jsonParseException) {
            err.setCode("JsonParseException");
            String parseMessage = jsonParseException.getMessage()
                    .replaceAll("Source: [^;]+; ", "")
                    .replaceAll(" \\(code \\d+\\)", "")
                    .replace("\n", "");
            err.setMessage(parseMessage);
        } else {
            err.setMessage("JSON body has errors or is missing");
            try {
                JsonPath.parse(message);
            } catch (Exception jsonParseException) {
                log.error("Error while parsing JSON", jsonParseException);
            }
            err.setCode("MissingJsonException");
        }
        errors.add(err);
    }

    /**
     * Builds a user-facing message for {@link JsonMappingException} causes when field/type hints are present.
     */
    private String resolveJsonMappingMessage(String message) {
        Matcher fieldMatcher = JSON_MAPPING_FIELD_PATTERN.matcher(message);
        if (fieldMatcher.find()) {
            String objectName = fieldMatcher.group(1);
            Matcher typeMatcher = JSON_MAPPING_TYPE_PATTERN.matcher(message);
            String objectType = typeMatcher.find() ? typeMatcher.group(1) : "unknown";
            return "Failed to parse field - " + objectName + ". Expected type is " + objectType;
        }
        return "Failed to deserialize certain JSON fields";
    }

    /**
     * Adds a generic server error when no more specific mapping was produced.
     */
    private void applyDefaultErrorIfNeeded(HttpServletRequest request, Exception ex, ErrorRes errorRes) {
        if (errorRes.getErrors() == null || errorRes.getErrors().isEmpty()) {
            String exceptionName = ex.getClass().getSimpleName();
            String exceptionMessage = ex.getMessage();
            errorRes.setErrors(new ArrayList<>(Collections.singletonList(
                    new Error(exceptionName, "An unhandled exception occurred on the server", exceptionMessage, null))));
            if (tracerProperties.isShouldPublishErrorDetailsFlag()) {
                prepareErrorDetailsAndInvokeExceptionHandler(request, ex);
            }
        }
    }

    /**
     * Optionally attaches a full stack trace to the first error when {@code tracer.errors.provideExceptionInDetails} is enabled.
     */
    private void enrichErrorDescriptions(Exception ex, ErrorRes errorRes) {
        if (provideExceptionInDetails && errorRes.getErrors() != null && !errorRes.getErrors().isEmpty()) {
            StringWriter sw = new StringWriter();
            try (PrintWriter pw = new PrintWriter(sw)) {
                ex.printStackTrace(pw);
            }
            errorRes.getErrors().get(0).setDescription(sw.toString());
        }
    }

    /**
     * Reads the cached request body when the request was wrapped by {@link MultiReadRequestWrapper}.
     */
    private static String readRequestBody(HttpServletRequest request) {
        try {
            if (request instanceof MultiReadRequestWrapper) {
                ServletInputStream stream = request.getInputStream();
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            return UNABLE_TO_RETRIEVE_REQUEST_BODY_MSG;
        } catch (IOException ignored) {
            return UNABLE_TO_RETRIEVE_REQUEST_BODY_MSG;
        }
    }

    /**
     * This method is an overloaded sister method of error handling interceptor method
     * to enable modules to invoke it based on the error details they have prepared
     * to allow them to store these errors and retry them.
     *
     * @param errorDetails list of error details to index
     */
    public void exceptionHandler(List<ErrorDetail> errorDetails) {
        errorDetails.forEach(errorDetail ->
                errorDetail.getErrors().forEach(errorEntity -> {
                    Exception nested = errorEntity.getException();
                    log.error(EXCEPTION_CAUGHT_IN_TRACER_MSG, nested);
                }));

        List<ErrorDetailDTO> errorDetailsForIndexing = new ArrayList<>();
        AuditDetails auditDetails = AuditDetails.builder()
                .createdTime(System.currentTimeMillis())
                .lastModifiedTime(System.currentTimeMillis())
                .build();

        errorDetails.forEach(errorDetail -> {
            ErrorDetailDTO errorDetailDTO = new ErrorDetailDTO();
            BeanUtils.copyProperties(errorDetail, errorDetailDTO);
            errorDetailDTO.setAuditDetails(auditDetails);
            errorDetailDTO.setStatus(Status.PENDING);

            if (ObjectUtils.isEmpty(errorDetailDTO.getApiDetails().getId())) {
                errorDetailDTO.setUuid(UUID.randomUUID().toString());
                errorDetailDTO.setRetryCount(0);
            } else {
                errorDetailDTO.setUuid(errorDetailDTO.getApiDetails().getId());
            }

            errorDetailsForIndexing.add(errorDetailDTO);
        });

        errorQueueProducer.sendErrorDetails(errorDetailsForIndexing);
    }

    private void prepareErrorDetailsAndInvokeExceptionHandler(HttpServletRequest request, Exception ex) {
        String contentType = request.getContentType();
        String body = readRequestBody(request);

        ApiDetails apiDetails = new ApiDetails();
        apiDetails.setRequestBody(body);
        apiDetails.setContentType(contentType);
        apiDetails.setUrl(request.getRequestURL().toString());

        ErrorEntity errorEntity = new ErrorEntity();
        errorEntity.setErrorType(ErrorType.RECOVERABLE);
        errorEntity.setErrorMessage(ex.getMessage());
        errorEntity.setErrorCode(UNHANDLED_EXCEPTION_ERROR_CODE);
        errorEntity.setException(ex);

        ErrorDetail errorDetail = new ErrorDetail();
        errorDetail.setApiDetails(apiDetails);
        errorDetail.setErrors(Collections.singletonList(errorEntity));

        exceptionHandler(Collections.singletonList(errorDetail));
    }

    private List<Error> getBindingErrors(BindingResult bindingResult, List<Error> errors) {
        List<ObjectError> objectErrors = bindingResult.getAllErrors();
        for (ObjectError objectError : objectErrors) {
            Error error = new Error();
            String[] codes = objectError.getCodes();
            error.setCode(codes[0]);
            error.setMessage(objectError.getDefaultMessage());
            errors.add(error);
        }
        return errors;
    }

    private void populateCustomErrors(CustomException customException, List<Error> errors) {
        Map<String, String> map = customException.getErrors();
        if (map != null && !map.isEmpty()) {
            for (Map.Entry<String, String> entry : map.entrySet()) {
                Error error = new Error();
                error.setCode(entry.getKey());
                error.setMessage(entry.getValue());
                errors.add(error);
            }
        } else {
            Error error = new Error();
            error.setCode(customException.getCode());
            error.setMessage(customException.getMessage());
            errors.add(error);
        }
    }

    void sendErrorMessage(String body, Exception ex, String source, boolean isJsonContentType) {
        publishToErrorQueue(body, ex, source, null, isJsonContentType);
    }

    void sendErrorMessage(String body, Exception ex, String source, ErrorRes errorRes, boolean isJsonContentType) {
        publishToErrorQueue(body, ex, source, errorRes, isJsonContentType);
    }

    /**
     * Builds and sends an {@link ErrorQueueContract} when error publishing is enabled in tracer properties.
     */
    private void publishToErrorQueue(
            String body, Exception ex, String source, ErrorRes errorRes, boolean isJsonContentType) {
        if (!tracerProperties.isErrorsPublish()) {
            return;
        }
        Object requestBody = body;
        if (isJsonContentType) {
            try {
                DocumentContext documentContext = JsonPath.parse(body);
                requestBody = documentContext.json();
            } catch (Exception exception) {
                requestBody = body;
            }
        }

        StackTraceElement[] elements = ex.getStackTrace();
        ErrorQueueContract.ErrorQueueContractBuilder builder = ErrorQueueContract.builder()
                .id(UUID.randomUUID().toString())
                .correlationId(MDC.get(CORRELATION_ID_MDC))
                .body(requestBody)
                .source(source)
                .ts(Instant.now().toEpochMilli())
                .exception(Arrays.asList(elements))
                .message(ex.getMessage());
        if (errorRes != null) {
            builder.errorRes(errorRes);
        }
        errorQueueProducer.sendMessage(builder.build());
    }
}