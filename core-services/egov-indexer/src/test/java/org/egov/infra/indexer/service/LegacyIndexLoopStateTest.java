package org.egov.infra.indexer.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.indexer.web.contract.APIDetails;
import org.egov.infra.indexer.web.contract.LegacyIndexRequest;
import org.egov.infra.indexer.web.contract.PaginationDetails;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LegacyIndexLoopStateTest {

    @Test
    void constructor_usesDefaultPageSizeWhenMaxPageSizeNull() {
        LegacyIndexRequest request = LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .apiDetails(APIDetails.builder()
                        .paginationDetails(PaginationDetails.builder()
                                .maxRecords(0)
                                .startingOffset(0)
                                .build())
                        .build())
                .build();
        LegacyIndexLoopState state = new LegacyIndexLoopState(request, 42);
        assertThat(state.size).isEqualTo(42);
    }

    @Test
    void constructor_defaultsNullStartingOffsetToZero() {
        LegacyIndexRequest request = LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .apiDetails(APIDetails.builder()
                        .paginationDetails(PaginationDetails.builder()
                                .maxRecords(0)
                                .maxPageSize(5)
                                .build())
                        .build())
                .build();
        LegacyIndexLoopState state = new LegacyIndexLoopState(request, 100);
        assertThat(state.offset).isZero();
        assertThat(state.count).isZero();
    }

    @Test
    void shouldStopForMaxRecords_marksDoneWhenLimitReached() {
        LegacyIndexRequest request = LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .apiDetails(APIDetails.builder()
                        .paginationDetails(PaginationDetails.builder()
                                .maxRecords(5)
                                .startingOffset(0)
                                .maxPageSize(10)
                                .build())
                        .build())
                .build();
        LegacyIndexLoopState state = new LegacyIndexLoopState(request, 100);
        state.presentCount = 5;
        assertThat(state.shouldStopForMaxRecords()).isTrue();
        assertThat(state.isProcessDone()).isTrue();
    }

    @Test
    void finalizeCountOnEmptyPage_adjustsCountWhenEqualToPageSize() {
        LegacyIndexRequest request = baseRequest(0, 10);
        LegacyIndexLoopState state = new LegacyIndexLoopState(request, 100);
        state.count = 10;
        state.presentCount = 3;
        state.finalizeCountOnEmptyPage();
        assertThat(state.count).isEqualTo(3);
    }

    @Test
    void finalizeCountOnEmptyPage_adjustsCountWhenAbovePageSize() {
        LegacyIndexRequest request = baseRequest(0, 10);
        LegacyIndexLoopState state = new LegacyIndexLoopState(request, 100);
        state.count = 25;
        state.presentCount = 4;
        state.finalizeCountOnEmptyPage();
        assertThat(state.count).isEqualTo(19);
    }

    @Test
    void shouldStopForMaxRecords_falseWhenBelowLimit() {
        LegacyIndexRequest request = baseRequest(0, 10);
        LegacyIndexRequest withMax = LegacyIndexRequest.builder()
                .requestInfo(request.getRequestInfo())
                .apiDetails(APIDetails.builder()
                        .paginationDetails(PaginationDetails.builder()
                                .maxRecords(10)
                                .startingOffset(0)
                                .maxPageSize(5)
                                .build())
                        .build())
                .build();
        LegacyIndexLoopState state = new LegacyIndexLoopState(withMax, 100);
        state.presentCount = 2;
        assertThat(state.shouldStopForMaxRecords()).isFalse();
        assertThat(state.isProcessDone()).isFalse();
    }

    @Test
    void advanceOffset_incrementsOffsetByPageSize() {
        LegacyIndexLoopState state = new LegacyIndexLoopState(baseRequest(3, 7), 100);
        state.advanceOffset();
        assertThat(state.offset).isEqualTo(10);
    }

    @Test
    void buildLegacyIndexRequestBody_usesProvidedRequestWhenPresent() {
        PaginationDetails pagination = PaginationDetails.builder().startingOffset(0).maxPageSize(10).maxRecords(0).build();
        LegacyIndexRequest request = LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .apiDetails(APIDetails.builder().request("preset").paginationDetails(pagination).build())
                .build();
        Object body = new LegacyIndexService(null, null, null, null, null, null)
                .buildLegacyIndexRequestBody(request);
        assertThat(body).isEqualTo("preset");
    }

    private static LegacyIndexRequest baseRequest(int offset, int pageSize) {
        return LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().build())
                .apiDetails(APIDetails.builder()
                        .paginationDetails(PaginationDetails.builder()
                                .startingOffset(offset)
                                .maxPageSize(pageSize)
                                .maxRecords(0)
                                .build())
                        .build())
                .build();
    }
}