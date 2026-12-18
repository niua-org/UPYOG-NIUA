package org.egov.infra.indexer.models;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IndexJobWrapperTest {

    @Test
    void builderAndEquality() {
        IndexJob job = IndexJob.builder().jobId("j1").build();
        IndexJobWrapper left = IndexJobWrapper.builder()
                .requestInfo(RequestInfo.builder().apiId("indexer").build())
                .job(job)
                .build();
        IndexJobWrapper right = IndexJobWrapper.builder()
                .requestInfo(RequestInfo.builder().apiId("indexer").build())
                .job(job)
                .build();

        assertThat(left).isEqualTo(right).hasSameHashCodeAs(right);
        assertThat(left.getJob().getJobId()).isEqualTo("j1");
    }

    @Test
    void equals_nullAndDifferentType() {
        IndexJobWrapper wrapper = IndexJobWrapper.builder().build();
        assertThat(wrapper.equals(null)).isFalse();
        assertThat(wrapper.equals("x")).isFalse();
        assertThat(wrapper.equals(wrapper)).isTrue();
    }

    @Test
    void equals_detectsRequestInfoAndJobDifferences() {
        IndexJob job = IndexJob.builder().jobId("j1").build();
        IndexJobWrapper base = IndexJobWrapper.builder()
                .requestInfo(RequestInfo.builder().apiId("a").build())
                .job(job)
                .build();
        assertThat(base).isNotEqualTo(IndexJobWrapper.builder()
                .requestInfo(RequestInfo.builder().apiId("b").build())
                .job(job)
                .build());
        assertThat(base).isNotEqualTo(IndexJobWrapper.builder()
                .requestInfo(RequestInfo.builder().apiId("a").build())
                .job(IndexJob.builder().jobId("j2").build())
                .build());
        assertThat(base.hashCode()).isEqualTo(base.hashCode());
    }

    @Test
    void noArgsConstructorAndSetters() {
        IndexJobWrapper wrapper = new IndexJobWrapper();
        wrapper.setJob(IndexJob.builder().jobId("x").build());
        assertThat(wrapper.getJob().getJobId()).isEqualTo("x");
    }
}
