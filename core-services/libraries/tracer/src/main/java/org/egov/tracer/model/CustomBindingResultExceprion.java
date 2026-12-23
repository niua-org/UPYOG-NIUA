package org.egov.tracer.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.validation.BindingResult;

@Getter
@AllArgsConstructor
public class CustomBindingResultExceprion extends RuntimeException {

    private static final long serialVersionUID = 4581677752337709974L;

    private final transient BindingResult bindingResult;
}