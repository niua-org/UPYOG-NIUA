package org.egov.infra.mdms.config;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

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

    @Value("${egov.mdms.data.delete.topic}")
    private String deleteMdmsDataTopicName;

    @Value("${egov.mdms.schema.delete.topic}")
    private String deleteSchemaTopicName;

    // Shared Kafka topics for every configuration type.
    @Value("${egov.mdms.config.save.topic}")
    private String saveConfigTopicName;

    @Value("${egov.mdms.config.staging.save.topic}")
    private String saveConfigStagingTopicName;

    @Value("${egov.mdms.config.status.update.topic}")
    private String updateConfigStatusTopicName;

    @Value("${egov.mdms.config.draft.update.topic}")
    private String updateConfigDraftTopicName;

    @Value("${workflow.host}")
    private String workflowHost;

    @Value("${workflow.transition.endpoint}")
    private String workflowTransitionEndpoint;

    // Fallback for existing THEME configurations.
    @Value("${theme.config.workflow.business.service}")
    private String configBusinessService;
}
