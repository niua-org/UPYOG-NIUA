package org.egov.garbageservice.web.models.garbage;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FeeEstimateTest {

    @Test
    void item_whenCreated_isNotNull() {
        assertThat(new FeeEstimateItem()).isNotNull();
    }

    @Test
    void itemBuilder_whenDefaultBuilds_isNotNull() {
        assertThat(FeeEstimateItem.builder().build()).isNotNull();
    }

    @Test
    void response_whenCreated_isNotNull() {
        assertThat(new FeeEstimateResponse()).isNotNull();
    }

    @Test
    void responseBuilder_whenDefaultBuilds_hasEmptyEstimate() {
        assertThat(FeeEstimateResponse.builder().build().getEstimate()).isEmpty();
    }
}
