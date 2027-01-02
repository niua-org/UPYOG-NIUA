package org.egov.tenant.domain.model;

import lombok.*;

import java.util.Date; // NOSONAR S2143 — API/DB timestamps; see SONAR_EXCEPTIONS.md

import static org.apache.commons.lang3.StringUtils.isEmpty;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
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
    private Date createdDate; // NOSONAR S2143
    private Long lastModifiedBy;
    private Date lastModifiedDate; // NOSONAR S2143
    private String shapeFileLocation;
    private String captcha;
    private String code;
   

    public boolean isValid() {
        return !isNameAbsent() && !isULBGradeAbsent();
    }

    public boolean isNameAbsent() {
        return isEmpty(name);
    }

    public boolean isULBGradeAbsent() {
        return isEmpty(ulbGrade);
    }
}
