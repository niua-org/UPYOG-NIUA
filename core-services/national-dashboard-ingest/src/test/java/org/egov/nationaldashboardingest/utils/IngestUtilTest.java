package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.egov.nationaldashboardingest.web.models.AuditDetails;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IngestUtilTest {

    private final IngestUtil ingestUtil = new IngestUtil();

    @Test
    void camelCasesFieldNames() {
        assertEquals("transactions", ingestUtil.convertFieldNameToCamelCase("Transactions"));
        assertEquals("Transactions", ingestUtil.capitalizeFieldName("transactions"));
    }

    @Test
    void enrichesDataAndMasterDocuments() {
        ObjectNode dataDoc = new ObjectMapper().createObjectNode();
        Data data = Data.builder()
                .date("01-01-2024").module("PT").region("R").state("S").ulb("U").ward("W")
                .auditDetails(AuditDetails.builder().createdBy("u").createdTime(1L).lastModifiedBy("u").lastModifiedTime(2L).build())
                .build();
        ingestUtil.enrichMetaDataInBaseDocumentStructureForDataIngest(dataDoc, data);
        assertEquals("PT", dataDoc.get("module").asText());

        ObjectNode masterDoc = new ObjectMapper().createObjectNode();
        MasterData masterData = MasterData.builder()
                .module("PT").region("R").state("S").ulb("U").financialYear("2023-24")
                .auditDetails(AuditDetails.builder().createdBy("u").createdTime(1L).lastModifiedBy("u").lastModifiedTime(2L).build())
                .build();
        ingestUtil.enrichMetaDataInBaseDocumentStructureForMasterDataIngest(masterDoc, masterData);
        assertEquals("2023-24", masterDoc.get("financialYear").asText());
    }
}