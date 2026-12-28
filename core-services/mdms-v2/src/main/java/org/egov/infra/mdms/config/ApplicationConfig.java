package org.egov.infra.mdms.config;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
@ToString
@Setter
@Getter
@Import({MultiStateInstanceUtil.class})
public class ApplicationConfig {

    @Value("${egov.mdms.schema.definition.save.topic}")
    private String saveSchemaDefinitionTopicName;

    @Value("${egov.mdms.data.save.topic}")
    private String saveMdmsDataTopicName;

    @Value("${egov.mdms.data.update.topic}")
    private String updateMdmsDataTopicName;

    @Value("${mdms.default.offset}")
    private Integer defaultOffset;

    @Value("${mdms.default.limit}")
    private Integer defaultLimit;

    @Value("${config.search.default.offset}")
    private Integer configSearchDefaultOffset;

    @Value("${config.search.default.limit}")
    private Integer configSearchDefaultLimit;

    /** Comma-separated HTTP(S) origins allowed to preview unpublished themes. */
    @Value("${config.theme.preview.allowed-origins:}")
    private String themePreviewAllowedOrigins;

    /** Base URL of egov-user for access-token verification. */
    @Value("${egov.user.host}")
    private String userHost;

    @Value("${egov.mdms.data.delete.topic}")
    private String deleteMdmsDataTopicName;

    @Value("${egov.mdms.schema.delete.topic}")
    private String deleteSchemaTopicName;

    /** Shared Kafka topic for saving configurations. */
    @Value("${egov.mdms.config.save.topic}")
    private String saveConfigTopicName;

    /** Shared Kafka topic for saving configuration drafts. */
    @Value("${egov.mdms.config.staging.save.topic}")
    private String saveConfigStagingTopicName;

    /** Shared Kafka topic for updating configuration drafts. */
    @Value("${egov.mdms.config.draft.update.topic}")
    private String updateConfigDraftTopicName;

    /** Host of the workflow service. */
    @Value("${workflow.host}")
    private String workflowHost;

    /** Workflow transition endpoint. */
    @Value("${workflow.transition.endpoint}")
    private String workflowTransitionEndpoint;

    /** Workflow business service used for new configurations. */
    @Value("${config.workflow.business.service}")
    private String configBusinessService;

    /** Legacy workflow business service used by in-flight theme requests. */
    @Value("${theme.config.legacy.business.service}")
    private String legacyThemeBusinessService;

    /** Workflow module assigned by MDMS rather than supplied by clients. */
    @Value("${config.workflow.module}")
    private String configWorkflowModule;

    /**
     * Creates the shared workflow client with bounded connection and response times.
     *
     * @param builder Spring's configured REST client builder
     * @return configured REST client
     */
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(5))
                .setReadTimeout(Duration.ofSeconds(30))
                .build();
    }
}
