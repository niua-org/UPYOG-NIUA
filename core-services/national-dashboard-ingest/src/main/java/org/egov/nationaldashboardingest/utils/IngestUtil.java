package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

@Slf4j
@Component
public class IngestUtil {

    private static final JsonNodeFactory JSON_NODES = JsonNodeFactory.instance;

    public String convertFieldNameToCamelCase(String fieldName) {
        char[] chars = fieldName.toCharArray();
        chars[0] = Character.toLowerCase(chars[0]);
        return new String(chars);
    }

    public String capitalizeFieldName(String fieldName) {
        char[] chars = fieldName.toCharArray();
        chars[0] = Character.toUpperCase(chars[0]);
        return new String(chars);
    }

    public void enrichMetaDataInBaseDocumentStructureForDataIngest(ObjectNode baseDocumentStructure, Data ingestData) {
        baseDocumentStructure.set(IngestConstants.DATE, JSON_NODES.textNode(ingestData.getDate()));
        baseDocumentStructure.set(IngestConstants.MODULE, JSON_NODES.textNode(ingestData.getModule()));
        baseDocumentStructure.set(IngestConstants.REGION, JSON_NODES.textNode(ingestData.getRegion()));
        baseDocumentStructure.set(IngestConstants.STATE, JSON_NODES.textNode(ingestData.getState()));
        baseDocumentStructure.set(IngestConstants.ULB, JSON_NODES.textNode(ingestData.getUlb()));
        baseDocumentStructure.set(IngestConstants.WARD, JSON_NODES.textNode(ingestData.getWard()));
        if (!ObjectUtils.isEmpty(ingestData.getAuditDetails())) {
            baseDocumentStructure.set(IngestConstants.CREATED_BY,
                    JSON_NODES.textNode(ingestData.getAuditDetails().getCreatedBy()));
            baseDocumentStructure.set(IngestConstants.CREATED_TIME,
                    JSON_NODES.numberNode(ingestData.getAuditDetails().getCreatedTime()));
            baseDocumentStructure.set(IngestConstants.LAST_MODIFIED_BY,
                    JSON_NODES.textNode(ingestData.getAuditDetails().getLastModifiedBy()));
            baseDocumentStructure.set(IngestConstants.LAST_MODIFIED_TIME,
                    JSON_NODES.numberNode(ingestData.getAuditDetails().getLastModifiedTime()));
        }
    }

    public void enrichMetaDataInBaseDocumentStructureForMasterDataIngest(ObjectNode baseDocumentStructure,
            MasterData masterData) {
        baseDocumentStructure.set(IngestConstants.MODULE, JSON_NODES.textNode(masterData.getModule()));
        baseDocumentStructure.set(IngestConstants.REGION, JSON_NODES.textNode(masterData.getRegion()));
        baseDocumentStructure.set(IngestConstants.STATE, JSON_NODES.textNode(masterData.getState()));
        baseDocumentStructure.set(IngestConstants.ULB, JSON_NODES.textNode(masterData.getUlb()));
        baseDocumentStructure.set(IngestConstants.FINANCIAL_YEAR, JSON_NODES.textNode(masterData.getFinancialYear()));
        if (!ObjectUtils.isEmpty(masterData.getAuditDetails())) {
            baseDocumentStructure.set(IngestConstants.CREATED_TIME,
                    JSON_NODES.numberNode(masterData.getAuditDetails().getCreatedTime()));
            baseDocumentStructure.set(IngestConstants.CREATED_BY,
                    JSON_NODES.textNode(masterData.getAuditDetails().getCreatedBy()));
            baseDocumentStructure.set(IngestConstants.LAST_MODIFIED_TIME,
                    JSON_NODES.numberNode(masterData.getAuditDetails().getLastModifiedTime()));
            baseDocumentStructure.set(IngestConstants.LAST_MODIFIED_BY,
                    JSON_NODES.textNode(masterData.getAuditDetails().getLastModifiedBy()));
        }
    }
}