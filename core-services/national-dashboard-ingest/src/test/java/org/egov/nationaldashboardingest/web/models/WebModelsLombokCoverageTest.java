package org.egov.nationaldashboardingest.web.models;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class WebModelsLombokCoverageTest {

    @Test
    void email_equalsHashCodeAndConstructors() {
        Email left = email(true);
        Email right = email(true);
        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left, left);
        assertNotEquals(left, null);
        assertNotEquals(left, "other");
        assertNotEquals(left, email(false));

        Email differingSubject = email(true);
        differingSubject.setSubject("other");
        assertNotEquals(left, differingSubject);

        Email differingBody = email(true);
        differingBody.setBody("other");
        assertNotEquals(left, differingBody);

        Email differingRecipients = email(true);
        differingRecipients.setEmailTo(Set.of("other@example.com"));
        assertNotEquals(left, differingRecipients);

        Attachments attachments = new Attachments();
        attachments.setFileName("file.txt");
        Email withAttachments = email(true);
        withAttachments.setAttachments(attachments);
        assertNotEquals(left, withAttachments);

        Email nullRecipients = email(true);
        nullRecipients.setEmailTo(null);
        assertNotEquals(left, nullRecipients);

        Email noArgs = new Email();
        noArgs.setSubject("s");
        assertNotNull(noArgs.toString());

        Email allArgs = new Email(Set.of("a@b.com"), "s", "b", true, noArgs.getAttachments());
        assertEquals("s", allArgs.getSubject());
    }

    @Test
    void bulkIngestJobRequest_equalsHashCodeBranches() {
        BulkIngestJob job = BulkIngestJob.builder().id("1").fileName("f").stateCode("pb").status("INIT").build();
        BulkIngestJobRequest left = BulkIngestJobRequest.builder().requestInfo(new RequestInfo()).bulkIngestJob(job).build();
        BulkIngestJobRequest right = BulkIngestJobRequest.builder().requestInfo(new RequestInfo()).bulkIngestJob(job).build();
        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertNotEquals(left, null);
        assertNotEquals(left, "other");
        assertNotEquals(left, BulkIngestJobRequest.builder().bulkIngestJob(job).build());
        assertNotEquals(left, BulkIngestJobRequest.builder().requestInfo(new RequestInfo()).build());

        BulkIngestJobRequest nullJob = BulkIngestJobRequest.builder().requestInfo(new RequestInfo()).bulkIngestJob(null).build();
        assertNotEquals(left, nullJob);

        BulkIngestJobRequest noArgs = new BulkIngestJobRequest();
        noArgs.setBulkIngestJob(job);
        assertNotNull(noArgs.toString());
    }

    @Test
    void responseAndRequestWrappers_useAllConstructors() throws Exception {
        ResponseInfo responseInfo = ResponseInfo.builder().status("ok").build();
        BulkIngestInitDetail detail = new BulkIngestInitDetail("f.xlsx", "pb");

        BulkIngestInitResponse noArgs = new BulkIngestInitResponse();
        noArgs.setStatus("SUCCESS");
        noArgs.setStatusCode(1);
        noArgs.setMessage("m");
        noArgs.setDetails(detail);
        noArgs.setResponseInfo(responseInfo);
        assertNotNull(noArgs.toString());

        BulkIngestInitResponse allArgs = new BulkIngestInitResponse(responseInfo, "SUCCESS", 1, "m", detail);
        assertEquals("SUCCESS", allArgs.getStatus());

        BulkIngestInitResponse built = BulkIngestInitResponse.builder()
                .responseInfo(responseInfo)
                .status("SUCCESS")
                .statusCode(1)
                .message("m")
                .details(detail)
                .build();
        assertEquals(detail, built.getDetails());

        RequestInfoWrapper wrapperNoArgs = new RequestInfoWrapper();
        wrapperNoArgs.setRequestInfo(new RequestInfo());
        RequestInfoWrapper wrapperAllArgs = new RequestInfoWrapper(new RequestInfo());
        RequestInfoWrapper wrapperBuilt = RequestInfoWrapper.builder().requestInfo(new RequestInfo()).build();
        assertNotNull(wrapperNoArgs.getRequestInfo());
        assertNotNull(wrapperAllArgs.getRequestInfo());
        assertNotNull(wrapperBuilt.getRequestInfo());

    }

    @Test
    void ingestAndMasterModels_toStringAndConstructors() {
        RequestInfo requestInfo = NationalDashboardTestFixtures.requestInfo("u", "pb");
        Data data = NationalDashboardTestFixtures.sampleMetricData();

        IngestRequest ingestNoArgs = new IngestRequest();
        ingestNoArgs.setIngestData(List.of(data));
        ingestNoArgs.setRequestInfo(requestInfo);
        assertNotNull(ingestNoArgs.toString());

        IngestResponse ingestResponse = IngestResponse.builder()
                .responseInfo(ResponseInfo.builder().build())
                .responseHash(List.of(1, 2, 3))
                .build();
        assertNotNull(new IngestResponse().toString());
        assertNotNull(ingestResponse.toString());
        assertNotNull(new IngestResponse(ingestResponse.getResponseInfo(), ingestResponse.getResponseHash()).toString());

        MasterData masterData = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        MasterDataRequest masterRequest = new MasterDataRequest(masterData, requestInfo);
        assertNotNull(masterRequest.toString());
        assertNotNull(new MasterDataRequest().toString());
        MasterDataResponse masterResponse = MasterDataResponse.builder().responseInfo(ResponseInfo.builder().build()).build();
        assertNotNull(masterResponse.toString());
        assertNotNull(new MasterDataResponse(masterResponse.getResponseInfo()).toString());
        assertNotNull(new MasterData().toString());

        IngestRowData row = new IngestRowData(requestInfo, data);
        assertNotNull(row.toString());
        assertNotNull(IngestRowData.builder().data(data).requestInfo(requestInfo).build().toString());

        BulkIngestInitRequest initRequest = new BulkIngestInitRequest(detail(), requestInfo);
        assertNotNull(initRequest.toString());
        assertNotNull(BulkIngestInitRequest.builder().details(detail()).requestInfo(requestInfo).build().toString());
        BulkIngestInitRequest initNoArgs = new BulkIngestInitRequest();
        initNoArgs.setDetails(detail());
        initNoArgs.setRequestInfo(requestInfo);
        assertNotNull(initNoArgs.toString());

        BulkIngestJob job = new BulkIngestJob("id", "f", "pb", "INIT", 1, 0, 1L, 2L);
        assertNotNull(job.toString());
        BulkIngestJob defaulted = BulkIngestJob.builder().fileName("f").build();
        assertEquals(0, defaulted.getTotalRowsProcessed());
        assertEquals(0, defaulted.getFailedRowsCount());
        BulkIngestJob emptyJob = new BulkIngestJob();
        emptyJob.setFileName("f");
        assertNotNull(emptyJob.toString());

        ProducerPOJO producer = new ProducerPOJO(requestInfo, List.of());
        assertNotNull(producer.toString());
        assertNotNull(ProducerPOJO.builder().requestInfo(requestInfo).records(List.of()).build().toString());
        assertNotNull(new ProducerPOJO().toString());

        AckEntity ack = new AckEntity("u", "k");
        assertEquals("u", ack.getUuid());
        assertNotNull(AckEntity.builder().uuid("u").datakey("k").build().toString());
    }

    @Test
    void auditDetails_allConstructors() {
        AuditDetails built = AuditDetails.builder()
                .createdBy("c")
                .lastModifiedBy("m")
                .createdTime(1L)
                .lastModifiedTime(2L)
                .build();
        AuditDetails noArgs = new AuditDetails();
        noArgs.setCreatedBy("c");
        AuditDetails allArgs = new AuditDetails("c", "m", 1L, 2L);
        assertNotNull(built.toString());
        assertNotNull(noArgs.toString());
        assertNotNull(allArgs.toString());
    }

    private static BulkIngestInitDetail detail() {
        return new BulkIngestInitDetail("demo.xlsx", "pb");
    }

    private static Email email(boolean html) {
        return Email.builder()
                .emailTo(Set.of("user@example.com"))
                .subject("subject")
                .body("body")
                .isHTML(html)
                .attachments(null)
                .build();
    }
}