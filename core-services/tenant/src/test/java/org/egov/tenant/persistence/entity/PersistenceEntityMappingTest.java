package org.egov.tenant.persistence.entity;

import org.egov.tenant.domain.model.TenantType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date; // NOSONAR S2143 — persistence entity timestamps

import static org.assertj.core.api.Assertions.assertThat;

@SuppressWarnings("java:S5961")
class PersistenceEntityMappingTest {

    private static final Date FIXED = Date.from(Instant.parse("2024-06-15T12:00:00Z"));

    @Test
    void cityEntity_gettersAndToDomain() {
        City city = City.builder().id(1L).name("n").localName("ln").districtCode("dc").districtName("dn")
                .regionName("rn").longitude(1d).latitude(2d).tenantCode("t").ulbGrade("g").createdBy(1L)
                .createdDate(FIXED).lastModifiedBy(2L).lastModifiedDate(FIXED).shapeFileLocation("s").captcha("c")
                .code("code").build();
        assertThat(city)
            .extracting(City::getId, City::getName, City::getLocalName, City::getDistrictCode, City::getDistrictName,
                    City::getRegionName, City::getLongitude, City::getLatitude, City::getTenantCode, City::getUlbGrade,
                    City::getCreatedBy, City::getCreatedDate, City::getLastModifiedBy, City::getLastModifiedDate,
                    City::getShapeFileLocation, City::getCaptcha, City::getCode)
            .containsExactly(1L, "n", "ln", "dc", "dn", "rn", 1d, 2d, "t", "g", 1L, FIXED, 2L, FIXED, "s", "c", "code");
        assertThat(city.toDomain().getCode()).isEqualTo("code");
    }

    @Test
    void tenantEntity_gettersAndToDomain() {
        Tenant tenant = Tenant.builder().id(2L).code("pb").name("n").description("d").logoId("l").imageId("i")
                .domainUrl("url").type(TenantType.CITY).createdBy(1L).createdDate(FIXED).lastModifiedBy(2L)
                .lastModifiedDate(FIXED).twitterUrl("tw").facebookUrl("fb").emailId("e").address("a")
                .contactNumber("c").helplineNumber("h").build();
        assertThat(tenant)
            .extracting(Tenant::getId, Tenant::getCode, Tenant::getName, Tenant::getDescription, Tenant::getLogoId,
                    Tenant::getImageId, Tenant::getDomainUrl, Tenant::getType, Tenant::getCreatedBy, Tenant::getCreatedDate,
                    Tenant::getLastModifiedBy, Tenant::getLastModifiedDate, Tenant::getTwitterUrl, Tenant::getFacebookUrl,
                    Tenant::getEmailId, Tenant::getAddress, Tenant::getContactNumber, Tenant::getHelplineNumber)
            .containsExactly(2L, "pb", "n", "d", "l", "i", "url", TenantType.CITY, 1L, FIXED, 2L, FIXED, "tw", "fb", "e", "a", "c", "h");
        assertThat(tenant.toDomain().getHelpLineNumber()).isEqualTo("h");
    }
}