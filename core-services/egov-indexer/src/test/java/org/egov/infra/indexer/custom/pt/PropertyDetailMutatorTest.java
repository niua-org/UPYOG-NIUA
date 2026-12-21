package org.egov.infra.indexer.custom.pt;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyDetailMutatorTest {

    @Test
    void addItemMethods_initializeCollectionsAndSkipDuplicateUnits() {
        PropertyDetail detail = new PropertyDetail();
        Unit unit = new Unit();
        unit.setId("u1");

        detail.addUnitsItem(unit).addUnitsItem(unit);
        detail.addDocumentsItem(new Document());
        detail.addOwnersItem(new OwnerInfo());

        assertThat(detail.getUnits()).hasSize(1);
        assertThat(detail.getDocuments()).hasSize(1);
        assertThat(detail.getOwners()).hasSize(1);
    }

    @Test
    void enums_fromValue_coverKnownAndUnknownLabels() {
        assertThat(PropertyDetail.SourceEnum.fromValue("MUNICIPAL_RECORDS"))
                .isEqualTo(PropertyDetail.SourceEnum.MUNICIPAL_RECORDS);
        assertThat(PropertyDetail.SourceEnum.fromValue("unknown")).isNull();
        assertThat(PropertyDetail.ChannelEnum.fromValue("SYSTEM")).isEqualTo(PropertyDetail.ChannelEnum.SYSTEM);
        for (PropertyDetail.ChannelEnum value : PropertyDetail.ChannelEnum.values()) {
            assertThat(PropertyDetail.ChannelEnum.fromValue(value.toString())).isEqualTo(value);
        }
        assertThat(PropertyDetail.ChannelEnum.fromValue("unknown")).isNull();
    }
}