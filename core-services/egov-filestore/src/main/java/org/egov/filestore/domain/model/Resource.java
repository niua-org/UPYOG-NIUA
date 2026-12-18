package org.egov.filestore.domain.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class Resource {
    private String contentType;
    private String fileName;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @JsonProperty("resource")
    private org.springframework.core.io.Resource fileResource;
    private String tenantId;
    private String fileSize;

    public org.springframework.core.io.Resource getResource() {
        return fileResource;
    }

    public void setResource(org.springframework.core.io.Resource resource) {
        this.fileResource = resource;
    }
}