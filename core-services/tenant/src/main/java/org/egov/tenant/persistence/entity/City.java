package org.egov.tenant.persistence.entity;

import lombok.Builder;
import lombok.Getter;

import java.util.Date;

/** JDBC row mapping uses {@link Date} for timestamp columns; see {@code SONAR_EXCEPTIONS.md}. */
@SuppressWarnings("java:S2143")
@Getter
@Builder
public class City {

    private Long id;
    private String name;
    private String localName;
    private String districtCode;
    private String districtName;
    private String regionName;
    private Double longitude;
    private Double latitude;
    private String tenantCode;
    private String ulbGrade;
    private Long createdBy;
    private Date createdDate;
    private Long lastModifiedBy;
    private Date lastModifiedDate;
    private String shapeFileLocation;
    private String captcha;
    private String code;

    public org.egov.tenant.domain.model.City toDomain() {
        return org.egov.tenant.domain.model.City.builder()
            .id(id)
            .name(name)
            .localName(localName)
            .districtCode(districtCode)
            .districtName(districtName)
            .regionName(regionName)
            .longitude(longitude)
            .latitude(latitude)
            .tenantCode(tenantCode)
            .ulbGrade(ulbGrade)
            .createdBy(createdBy)
            .createdDate(createdDate)
            .lastModifiedBy(lastModifiedBy)
            .lastModifiedDate(lastModifiedDate)
            .shapeFileLocation(shapeFileLocation)
            .captcha(captcha)
            .code(code)
            .build();
    }
}