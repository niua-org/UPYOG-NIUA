package org.egov.infra.indexer.custom.bpa;

import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BPAResponseCoverageTest {

    @Test
    void allArgsConstructor_equals_toStringAndFluentMutators() {
        ResponseInfo info = new ResponseInfo();
        BPAResponse left = new BPAResponse(info, Collections.emptyList(), 3);
        BPAResponse right = new BPAResponse(info, Collections.emptyList(), 3);

        assertThat(left.getCount()).isEqualTo(3);
        assertThat(left.getResponseInfo()).isSameAs(info);
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        assertThat(left.toString()).contains("responseInfo");

        BPAResponse mutated = left.responseInfo(info).BPA(List.of());
        assertThat(mutated.getBPA()).isEmpty();

        BPAResponse nullBpa = new BPAResponse(info, null, 1);
        assertThat(left).isNotEqualTo(nullBpa);
    }
}