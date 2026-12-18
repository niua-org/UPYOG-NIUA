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
        assertThat(city.getId()).isEqualTo(1L);
        assertThat(city.getName()).isEqualTo("n");
        assertThat(city.getLocalName()).isEqualTo("ln");
        assertThat(city.getDistrictCode()).isEqualTo("dc");
        assertThat(city.getDistrictName()).isEqualTo("dn");
        assertThat(city.getRegionName()).isEqualTo("rn");
        assertThat(city.getLongitude()).isEqualTo(1d);
        assertThat(city.getLatitude()).isEqualTo(2d);
        assertThat(city.getTenantCode()).isEqualTo("t");
        assertThat(city.getUlbGrade()).isEqualTo("g");
        assertThat(city.getCreatedBy()).isEqualTo(1L);
        assertThat(city.getCreatedDate()).isSameAs(now);
        assertThat(city.getLastModifiedBy()).isEqualTo(2L);
        assertThat(city.getLastModifiedDate()).isSameAs(now);
        assertThat(city.getShapeFileLocation()).isEqualTo("s");
        assertThat(city.getCaptcha()).isEqualTo("c");
        assertThat(city.getCode()).isEqualTo("code");
        assertThat(city.toDomain().getCode()).isEqualTo("code");

        Tenant tenant = Tenant.builder().id(2L).code("pb").name("n").description("d").logoId("l").imageId("i")
                .domainUrl("url").type(TenantType.CITY).createdBy(1L).createdDate(now).lastModifiedBy(2L)
                .lastModifiedDate(now).twitterUrl("tw").facebookUrl("fb").emailId("e").address("a")
                .contactNumber("c").helplineNumber("h").build();
        assertThat(tenant.getId()).isEqualTo(2L);
        assertThat(tenant.getCode()).isEqualTo("pb");
        assertThat(tenant.getName()).isEqualTo("n");
        assertThat(tenant.getDescription()).isEqualTo("d");
        assertThat(tenant.getLogoId()).isEqualTo("l");
        assertThat(tenant.getImageId()).isEqualTo("i");
        assertThat(tenant.getDomainUrl()).isEqualTo("url");
        assertThat(tenant.getType()).isEqualTo(TenantType.CITY);
        assertThat(tenant.getCreatedBy()).isEqualTo(1L);
        assertThat(tenant.getCreatedDate()).isSameAs(now);
        assertThat(tenant.getLastModifiedBy()).isEqualTo(2L);
        assertThat(tenant.getLastModifiedDate()).isSameAs(now);
        assertThat(tenant.getTwitterUrl()).isEqualTo("tw");
        assertThat(tenant.getFacebookUrl()).isEqualTo("fb");
        assertThat(tenant.getEmailId()).isEqualTo("e");
        assertThat(tenant.getAddress()).isEqualTo("a");
        assertThat(tenant.getContactNumber()).isEqualTo("c");
        assertThat(tenant.getHelplineNumber()).isEqualTo("h");
        assertThat(tenant.toDomain().getHelpLineNumber()).isEqualTo("h");
    }
}