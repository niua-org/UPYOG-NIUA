package org.egov.infra.indexer.web.contract;

import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ESResponseWrapperCoverageTest {

    static final class CanEqualFalse extends ESResponseWrapper {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void equals_coversNullFieldsDifferentReferencesAndCanEqual() {
        ESResponseWrapper left = new ESResponseWrapper();
        ESResponseWrapper right = new ESResponseWrapper();
        assertThat(left).isEqualTo(right);

        left.setEsResponse("body");
        right.setEsResponse(new String("body"));
        assertThat(left).isEqualTo(right);

        left.setResponseInfo(null);
        right.setResponseInfo(new ResponseInfo());
        assertThat(left).isNotEqualTo(right);

        left.setResponseInfo(new ResponseInfo());
        right.setResponseInfo(null);
        assertThat(left).isNotEqualTo(right);

        ESResponseWrapper distinctInfo = new ESResponseWrapper();
        distinctInfo.setResponseInfo(new ResponseInfo());
        distinctInfo.setEsResponse("x");
        assertThat(left).isNotEqualTo(distinctInfo);

        assertThat(left).isNotEqualTo(new CanEqualFalse());
        left.hashCode();
    }
}