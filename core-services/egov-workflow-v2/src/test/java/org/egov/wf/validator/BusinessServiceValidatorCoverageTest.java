package org.egov.wf.validator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;

import org.egov.tracer.model.CustomException;
import org.egov.wf.repository.BusinessServiceRepository;
import org.egov.wf.web.models.Action;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.BusinessServiceRequest;
import org.egov.wf.web.models.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BusinessServiceValidatorCoverageTest {

    @Mock
    private BusinessServiceRepository repository;

    private BusinessServiceValidator validator;

    @BeforeEach
    void setUp() {
        validator = new BusinessServiceValidator(repository);
    }

    @Test
    void validateCreateRequestPassesWhenNotInDb() {
        when(repository.getBusinessServices(any())).thenReturn(List.of());
        BusinessService service = businessService("TL", "bs-uuid");
        BusinessServiceRequest request = new BusinessServiceRequest();
        request.setBusinessServices(List.of(service));

        assertThatCode(() -> validator.validateCreateRequest(request)).doesNotThrowAnyException();
    }

    @Test
    void validateCreateRequestWhenDbReturnsMatchCoversExistsBranch() {
        BusinessService service = businessService("TL", "bs-uuid");
        when(repository.getBusinessServices(any())).thenReturn(List.of(service));
        BusinessServiceRequest request = new BusinessServiceRequest();
        request.setBusinessServices(List.of(service));

        // validateIfExists records existing services for create but does not throw (existing API behavior).
        assertThatCode(() -> validator.validateCreateRequest(request)).doesNotThrowAnyException();
    }

    @Test
    void validateUpdateFailsWhenDuplicateNestedEntities() {
        Action action = Action.builder().uuid("a1").tenantId("pb").currentState("A").action("FORWARD").nextState("B")
                .roles(List.of("EMPLOYEE")).build();
        State state = State.builder().uuid("s1").tenantId("pb").businessServiceId("bs").state("OPEN")
                .actions(List.of(action, action)).build();
        BusinessService service = BusinessService.builder().tenantId("pb").businessService("TL").uuid("bs-uuid")
                .states(List.of(state)).build();
        when(repository.getBusinessServices(any())).thenReturn(List.of(service));

        BusinessServiceRequest request = new BusinessServiceRequest();
        request.setBusinessServices(List.of(service));
        assertThatThrownBy(() -> validator.validateUpdate(request)).isInstanceOf(CustomException.class);
    }

    @Test
    void validateUpdateFailsWhenUuidMissingInDb() {
        BusinessService requestService = businessService("TL", "missing");
        when(repository.getBusinessServices(any())).thenReturn(List.of());
        BusinessServiceRequest request = new BusinessServiceRequest();
        request.setBusinessServices(List.of(requestService));

        assertThatThrownBy(() -> validator.validateUpdate(request)).isInstanceOf(CustomException.class);
    }

    private static BusinessService businessService(String code, String uuid) {
        Action action = Action.builder().uuid("act-1").tenantId("pb").currentState("A").action("FORWARD").nextState("B")
                .roles(List.of("EMPLOYEE")).build();
        State state = State.builder().uuid("st-1").tenantId("pb").businessServiceId("bs").state("OPEN")
                .actions(List.of(action)).build();
        return BusinessService.builder().tenantId("pb").businessService(code).uuid(uuid).states(List.of(state))
                .build();
    }
}
