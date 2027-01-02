package org.egov.infra.mdms.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Represents a generic MDMS configuration, including theme configurations.
 *
 * Theme configuration is maintained at state tenant level.
 * Separate configurations can be maintained for different theme types
 * like EMPLOYEE and CITIZEN.
 *
 * The actual theme details are stored as JSON structure to support
 * dynamic UI configurations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Config {

    /**
     * Unique identifier of the configuration record.
     * The shared request model accepts {@code themeId} as an input alias on
     * create, update, action and search endpoints.
     */
    @JsonAlias("themeId")
    private String id;

    /**
     * State level tenant identifier.
     *
     * Example:
     * pg
     */
    private String tenantId;

    /** Identifies the configuration category, for example THEME or FORM. */
    private String configType;

    /** Configuration deployment environment. */
    private String environment;

    /** Workflow business service assigned by MDMS. */
    private String businessService;

    /** Workflow module assigned by MDMS. */
    private String module;

    /** Optional metadata for configuration-specific extensions. */
    private Map<String, Object> additionalDetails;


    /**
     * Type of theme configuration.
     *
     * Supported values:
     * EMPLOYEE
     * CITIZEN
     */
    private String themeType;

    /**
     * JSON configuration containing theme details.
     *
     * Stores dynamic fields like:
     * theme
     * common
     * pages
     */
    @JsonProperty("config")
    private Map<String, Object> configData;

    /**
     * Indicates whether this configuration is active.
     */
    private Boolean isActive;

    /**
     * Workflow status of theme configuration.
     * Values: DRAFT, PENDING, APPROVED, REJECTED, DEPLOYED
     */
    private String status;

    /**
     * Workflow instance identifier.
     */
    private String workflowId;

    /**
     * User who created the configuration.
     */
    private String createdBy;

    /**
     * Timestamp when configuration was created.
     */
    private Long createdTime;

    /**
     * User who last modified the configuration.
     */
    private String lastModifiedBy;

    /**
     * Timestamp when configuration was last modified.
     */
    private Long lastModifiedTime;

    /** Display name used by theme configurations. */
    private String themeName;

    /** Indicates whether this configuration should become the default. */
    private Boolean setAsDefault;
}