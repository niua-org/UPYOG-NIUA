package org.egov.nationaldashboardingest.web.models;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class WebModelsCoverageTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void ackEntity_roundTrip() {
        AckEntity entity = AckEntity.builder().uuid("u").datakey("k").build();
        assertEquals("u", entity.getUuid());
        entity.setDatakey("key2");
        assertEquals("key2", entity.getDatakey());
    }

    @Test
    void emailAndEmailRequest_roundTrip() throws Exception {
        Attachments attachments = new Attachments();
        attachments.setFileName("a.txt");
        attachments.setContentType("text/plain");
        attachments.setContent(new byte[] { 1 });
        Email email = Email.builder()
                .emailTo(Set.of("a@b.com"))
                .subject("s")
                .body("b")
                .isHTML(true)
                .attachments(attachments)
                .build();
        EmailRequest request = EmailRequest.builder().email(email).requestInfo(new RequestInfo()).build();
        String json = objectMapper.writeValueAsString(request);
        EmailRequest parsed = objectMapper.readValue(json, EmailRequest.class);
        assertEquals(1, parsed.getEmail().getEmailTo().size());
    }

    @Test
    void bulkModels_roundTrip() throws Exception {
        BulkIngestJob job = BulkIngestJob.builder()
                .id("job-1")
                .fileName("f.xlsx")
                .stateCode("pb")
                .status("INIT")
                .totalRowsProcessed(10)
                .failedRowsCount(0)
                .build();
        BulkIngestJobRequest jobRequest = BulkIngestJobRequest.builder()
                .requestInfo(new RequestInfo())
                .bulkIngestJob(job)
                .build();
        assertNotNull(objectMapper.writeValueAsString(jobRequest));

        BulkIngestInitResponse initResponse = BulkIngestInitResponse.builder()
                .status("SUCCESS")
                .statusCode(1)
                .message("ok")
                .details(BulkIngestInitDetail.builder().fileName("f").stateCode("pb").build())
                .build();
        assertEquals("SUCCESS", initResponse.getStatus());
    }

    @Test
    void ingestAndMasterDataModels_roundTrip() throws Exception {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        IngestRequest ingestRequest = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb"))
                .ingestData(List.of(data))
                .build();
        IngestResponse ingestResponse = IngestResponse.builder()
                .responseInfo(ResponseInfo.builder().status("success").build())
                .build();
        MasterData masterData = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        MasterDataRequest masterDataRequest = MasterDataRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "pb"))
                .masterData(masterData)
                .build();
        MasterDataResponse masterDataResponse = MasterDataResponse.builder()
                .responseInfo(ResponseInfo.builder().status("success").build())
                .build();
        IngestAckData ack = IngestAckData.builder()
                .ackEntities(List.of(AckEntity.builder().uuid("u").datakey("k").build()))
                .build();
        IngestRowData row = IngestRowData.builder()
                .requestInfo(ingestRequest.getRequestInfo())
                .data(data)
                .build();

        assertNotNull(objectMapper.writeValueAsString(ingestRequest));
        assertNotNull(objectMapper.writeValueAsString(ingestResponse));
        assertNotNull(objectMapper.writeValueAsString(masterDataRequest));
        assertNotNull(objectMapper.writeValueAsString(masterDataResponse));
        assertNotNull(objectMapper.writeValueAsString(ack));
        assertNotNull(objectMapper.writeValueAsString(row));
    }

    @Test
    void auditDetails_andRequestInfoWrapper() {
        AuditDetails audit = AuditDetails.builder()
                .createdBy("c")
                .lastModifiedBy("m")
                .createdTime(1L)
                .lastModifiedTime(2L)
                .build();
        assertEquals("c", audit.getCreatedBy());

        RequestInfoWrapper wrapper = new RequestInfoWrapper(NationalDashboardTestFixtures.requestInfo("u", "pb"));
        assertNotNull(wrapper.getRequestInfo());
    }

    @Test
    void producerPojo_serializesKafkaPayloadShape() throws Exception {
        ProducerPOJO pojo = ProducerPOJO.builder()
                .requestInfo(new RequestInfo())
                .records(List.of(JsonNodeFactory.instance.objectNode().put("k", "v")))
                .build();
        assertEquals("v", objectMapper.readTree(objectMapper.writeValueAsString(pojo)).get("Records").get(0).get("k").asText());
    }

    @Test
    void dataModel_mutatesMetrics() {
        Data data = Data.builder()
                .date("01-01-2024")
                .module("PT")
                .state("S")
                .ulb("U")
                .ward("W")
                .region("R")
                .metrics(new HashMap<>(java.util.Map.of("transactions", 1)))
                .build();
        data.setMetrics(new HashMap<>(java.util.Map.of("transactions", 2)));
        assertEquals(2, data.getMetrics().get("transactions"));
    }
}