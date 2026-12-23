package org.egov.infra.indexer.custom.bpa.landInfo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LandInfoMutatorCoverageTest {

    @Test
    void occupancyType_exposesValueAndFromValue() {
        assertThat(OccupancyType.OWNER.getValue()).isEqualTo("OWNER");
        assertThat(OccupancyType.fromValue("TENANT")).isEqualTo(OccupancyType.TENANT);
        assertThat(OccupancyType.fromValue("unknown")).isNull();
    }

    @Test
    void addDocumentsAndUnitItems_initializeCollectionsWhenNull() {
        LandInfo landInfo = new LandInfo();
        landInfo.addDocumentsItem(new org.egov.infra.indexer.custom.bpa.Document());
        landInfo.addUnitItem(new Unit());

        assertThat(landInfo.getDocuments()).hasSize(1);
        assertThat(landInfo.getUnit()).hasSize(1);
    }
}