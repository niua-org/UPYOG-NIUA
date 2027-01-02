package org.egov.tenant.persistence.entity;

import lombok.Builder;
import lombok.Getter;
import org.egov.tenant.domain.model.TenantType;

import java.util.Date;

/** JDBC row mapping uses {@link Date} for timestamp columns; see {@code SONAR_EXCEPTIONS.md}. */
@SuppressWarnings("java:S2143")
@Getter
@Builder
public class Tenant {

    private Long id;
    private String code;
    private String name;
    private String description;
    private String logoId;
    private String imageId;
    private String domainUrl;
    private TenantType type;
    private Long createdBy;
    private Date createdDate;
    private Long lastModifiedBy;
    private Date lastModifiedDate;
    private String twitterUrl;
    private String facebookUrl;
    private String emailId;
    private String address;
    private String contactNumber;
    private String helplineNumber;

    public org.egov.tenant.domain.model.Tenant toDomain() {
        return org.egov.tenant.domain.model.Tenant.builder()
                .id(id)
                .code(code)
                .name(name)
                .description(description)
                .imageId(imageId)
                .logoId(logoId)
                .domainUrl(domainUrl)
                .type(type.toString())
                .twitterUrl(twitterUrl)
                .facebookUrl(facebookUrl)
                .emailId(emailId)
                .address(address)
                .contactNumber(contactNumber)
                .helpLineNumber(helplineNumber)
                .build();
    }
}