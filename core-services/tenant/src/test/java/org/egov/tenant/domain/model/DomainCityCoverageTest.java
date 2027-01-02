package org.egov.tenant.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date; // NOSONAR S2143 — mirrors API date fields in fixtures

import static org.assertj.core.api.Assertions.assertThat;

class DomainCityCoverageTest {

    @Test
    void noArgsConstructorAndGetters() {
        City city = new City();
        assertThat(city.isValid()).isFalse();
        assertThat(city.isNameAbsent()).isTrue();
        assertThat(city.isULBGradeAbsent()).isTrue();

        Date now = Date.from(Instant.parse("2024-06-15T12:00:00Z"));
        City built = City.builder().id(1L).name("name").localName("local").districtCode("dc")
                .districtName("dn").regionName("rn").longitude(1d).latitude(2d).tenantCode("tc")
                .ulbGrade("grade").createdBy(1L).createdDate(now).lastModifiedBy(2L).lastModifiedDate(now)
                .shapeFileLocation("shape").captcha("cap").code("code").build();

        assertThat(built.getId()).isEqualTo(1L);
        assertThat(built.getName()).isEqualTo("name");
        assertThat(built.getLocalName()).isEqualTo("local");
        assertThat(built.getDistrictCode()).isEqualTo("dc");
        assertThat(built.getDistrictName()).isEqualTo("dn");
        assertThat(built.getRegionName()).isEqualTo("rn");
        assertThat(built.getLongitude()).isEqualTo(1d);
        assertThat(built.getLatitude()).isEqualTo(2d);
        assertThat(built.getTenantCode()).isEqualTo("tc");
        assertThat(built.getUlbGrade()).isEqualTo("grade");
        assertThat(built.getCreatedBy()).isEqualTo(1L);
        assertThat(built.getCreatedDate()).isSameAs(now);
        assertThat(built.getLastModifiedBy()).isEqualTo(2L);
        assertThat(built.getLastModifiedDate()).isSameAs(now);
        assertThat(built.getShapeFileLocation()).isEqualTo("shape");
        assertThat(built.getCaptcha()).isEqualTo("cap");
        assertThat(built.getCode()).isEqualTo("code");
        assertThat(built.isValid()).isTrue();

        City allArgs = new City(1L, "name", "local", "dc", "dn", "rn", 1d, 2d, "tc", "grade", 1L, now, 2L, now,
                "shape", "cap", "code");
        assertThat(allArgs.getCode()).isEqualTo("code");
        assertThat(allArgs.isNameAbsent()).isFalse();
    }
}