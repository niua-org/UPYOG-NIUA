package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RemainingBranchCoverageTest {

    @Test
    void errorDetailListAndApiBranches() {
        ApiDetails api = ApiDetails.builder().id("id").build();
        ErrorEntity entity = ErrorEntity.builder().errorCode("e").build();
        ErrorDetail left = new ErrorDetail(api, List.of(entity));
        ErrorDetail right = new ErrorDetail(api, List.of(entity));
        assertEquals(left, right);

        ErrorDetail otherList = new ErrorDetail(api, List.of());
        assertNotEquals(left, otherList);

        ErrorDetail nullApi = new ErrorDetail();
        nullApi.setErrors(List.of(entity));
        assertNotEquals(left, nullApi);
    }

    @Test
    void errorEntityExceptionIdentityBranches() {
        RuntimeException shared = new RuntimeException("x");
        ErrorEntity a = new ErrorEntity();
        a.setException(shared);
        ErrorEntity b = new ErrorEntity();
        b.setException(shared);
        assertEquals(a, b);

        ErrorEntity c = new ErrorEntity();
        c.setException(new RuntimeException("x"));
        assertNotEquals(a, c);
    }

    @Test
    void apiDetailsMapAndAdditionalDetailsBranches() {
        ApiDetails a = new ApiDetails();
        a.setRequestHeaders(Map.of("k", "v"));
        ApiDetails b = new ApiDetails();
        b.setRequestHeaders(new HashMap<>(Map.of("k", "v")));
        assertEquals(a, b);

        ApiDetails c = new ApiDetails();
        c.setRequestHeaders(Map.of("k", "other"));
        assertNotEquals(a, c);

        a.setAdditionalDetails(1);
        b.setAdditionalDetails(1);
        assertEquals(a, b);
        c.setAdditionalDetails("1");
        assertNotEquals(a, c);
    }

    @Test
    void tracerPropertiesStringNullEmptyBranches() {
        TracerProperties withTopic = new TracerProperties();
        withTopic.setErrorsTopic("topic");
        TracerProperties defaults = new TracerProperties();
        assertNotEquals(withTopic, defaults);

        TracerProperties emptyString = new TracerProperties();
        emptyString.setErrorsTopic("");
        assertNotEquals(withTopic, emptyString);

        TracerProperties details = new TracerProperties();
        details.setErrorDetailsTopic("d");
        TracerProperties skip = new TracerProperties();
        skip.setFilterSkipPattern("/x");
        assertNotEquals(details, skip);

        TracerProperties allStrings = new TracerProperties();
        allStrings.setErrorsTopic("e");
        allStrings.setErrorDetailsTopic("d");
        allStrings.setFilterSkipPattern("p");
        TracerProperties same = new TracerProperties();
        same.setErrorsTopic("e");
        same.setErrorDetailsTopic("d");
        same.setFilterSkipPattern("p");
        assertEquals(allStrings, same);
    }
}