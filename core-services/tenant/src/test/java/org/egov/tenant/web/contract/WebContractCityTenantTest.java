package org.egov.tenant.web.contract;

import org.egov.tenant.domain.model.TenantType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebContractCityTenantTest {

    @Test
    void webCity_coversConstructorsAndMapping() {
        org.egov.tenant.domain.model.City domain = org.egov.tenant.domain.model.City.builder()
                .name("n").localName("ln").districtCode("dc").districtName("dn").regionName("rn")
                .longitude(1d).latitude(2d).ulbGrade("g").shapeFileLocation("s").captcha("c").code("code")
                .build();

        City fromDomain = new City(domain);
        assertThat(fromDomain.getName()).isEqualTo("n");
        assertThat(fromDomain.getLocalName()).isEqualTo("ln");
        assertThat(fromDomain.getDistrictCode()).isEqualTo("dc");
        assertThat(fromDomain.getDistrictName()).isEqualTo("dn");
        assertThat(fromDomain.getRegionName()).isEqualTo("rn");
        assertThat(fromDomain.getLongitude()).isEqualTo(1d);
        assertThat(fromDomain.getLatitude()).isEqualTo(2d);
        assertThat(fromDomain.getUlbGrade()).isEqualTo("g");
        assertThat(fromDomain.getShapeFileLocation()).isEqualTo("s");
        assertThat(fromDomain.getCaptcha()).isEqualTo("c");
        assertThat(fromDomain.getCode()).isEqualTo("code");
        assertThat(fromDomain.toDomain().getCode()).isEqualTo("code");

        City empty = new City();
        assertThat(empty.toDomain().getName()).isNull();
    }

    @Test
    void webTenant_coversConstructorsAndMapping() {
        org.egov.tenant.domain.model.City domainCity = org.egov.tenant.domain.model.City.builder()
                .name("city").ulbGrade("g").build();
        org.egov.tenant.domain.model.Tenant domainTenant = org.egov.tenant.domain.model.Tenant.builder()
                .code("pb").name("tenant").description("d").logoId("l").imageId("i").domainUrl("url")
                .type(TenantType.CITY.name()).twitterUrl("tw").facebookUrl("fb").emailId("e").address("a")
                .contactNumber("c").helpLineNumber("h").city(domainCity).build();

        City contractCity = new City(domainCity);
        Tenant fromDomain = new Tenant(domainTenant, contractCity);
        assertThat(fromDomain.getCode()).isEqualTo("pb");
        assertThat(fromDomain.getCity().getName()).isEqualTo("city");
        assertThat(fromDomain.toDomain().getCode()).isEqualTo("pb");

        Tenant viaBuilder = Tenant.builder().code("x").name("n").type("CITY").city(contractCity).build();
        assertThat(viaBuilder.getName()).isEqualTo("n");
        assertThat(new Tenant().toDomain().getCity()).isNull();
    }

    @Test
    void tenantSearchCriteria_builderAndAllArgs() {
        org.egov.tenant.domain.model.TenantSearchCriteria viaBuilder = org.egov.tenant.domain.model.TenantSearchCriteria
                .builder().tenantCodes(List.of("pb")).build();
        org.egov.tenant.domain.model.TenantSearchCriteria viaAllArgs = new org.egov.tenant.domain.model.TenantSearchCriteria(
                List.of("pb.amritsar"));
        assertThat(viaBuilder.getTenantCodes()).containsExactly("pb");
        assertThat(viaAllArgs.getTenantCodes()).containsExactly("pb.amritsar");
    }
}