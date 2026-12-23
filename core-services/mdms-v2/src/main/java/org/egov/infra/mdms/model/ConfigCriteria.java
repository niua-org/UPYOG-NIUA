package org.egov.infra.mdms.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Criteria for searching generic MDMS configurations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfigCriteria {

  private String tenantId;

  private String configType;

  private String environment;

  private String themeType;

  private String businessService;

  private String module;

  private String status;

  private Boolean isActive;

  private Integer offset;

  private Integer limit;
}