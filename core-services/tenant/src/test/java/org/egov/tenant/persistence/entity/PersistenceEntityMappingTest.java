package org.egov.tenant.persistence.entity;

import org.egov.tenant.domain.model.TenantType;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class PersistenceEntityMappingTest {

    @Test
    void persistenceEntities_mapToDomain() {
        Date now = new Date();
        City city = City.builder().id(1L).name("n").localName("ln").districtCode("dc").districtName("dn")
                .regionName("rn").longitude(1d).latitude(2d).tenantCode("t").ulbGrade("g").createdBy(1L)
                .createdDate(now).lastModifiedBy(2L).lastModifiedDate(now).shapeFileLocation("s").captcha("c")
                .code("code").build();
        assertThat(city.toDomain().getCode()).isEqualTo("code");

        Tenant tenant = Tenant.builder().id(2L).code("pb").name("n").description("d").logoId("l").imageId("i")
                .domainUrl("url").type(TenantType.CITY).createdBy(1L).createdDate(now).lastModifiedBy(2L)
                .lastModifiedDate(now).twitterUrl("tw").facebookUrl("fb").emailId("e").address("a")
                .contactNumber("c").helplineNumber("h").build();
        assertThat(tenant.toDomain().getHelpLineNumber()).isEqualTo("h");
    }
}