package org.egov.infra.indexer.custom.pt;

import lombok.*;

import java.time.Instant;

@Getter
@Setter
@Builder
@AllArgsConstructor
@EqualsAndHashCode(of = "code")
public class Role {
    private Long id;
    private String name;
    private String code;
    private String description;
    private Long createdBy;
    private Instant createdDate;
    private Long lastModifiedBy;
    private Instant lastModifiedDate;
    private String tenantId;

    public Role(){}

    public Role(org.egov.common.contract.request.Role role){
        this.setCode(role.getCode());
        this.setName(role.getName());
        this.setId(role.getId());
    }

}