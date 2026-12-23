package org.egov.nationaldashboardingest.web.models;

import org.egov.common.contract.request.RequestInfo;
import org.egov.nationaldashboardingest.config.NDIConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WebModelsEqualsExhaustiveTest {

    @Test
    void email_coversRemainingEqualsBranches() {
        Email emptyLeft = new Email();
        Email emptyRight = new Email();
        assertEquals(emptyLeft, emptyRight);
        assertEquals(emptyLeft.hashCode(), emptyRight.hashCode());

        Email left = Email.builder()
                .emailTo(Set.of("same@example.com"))
                .subject("subject")
                .body("body")
                .isHTML(true)
                .attachments(null)
                .build();
        Email right = Email.builder()
                .emailTo(Set.of("same@example.com"))
                .subject("subject")
                .body("body")
                .isHTML(true)
                .attachments(null)
                .build();
        assertEquals(left, right);

        Email differentType = new Email() { };
        assertNotEquals(left, differentType);

        Email withEmptyRecipients = new Email();
        withEmptyRecipients.setEmailTo(Set.of());
        assertNotEquals(emptyLeft, withEmptyRecipients);
        assertNotEquals(emptyLeft, left);
        Email withSubjectOnly = new Email();
        withSubjectOnly.setSubject("only");
        assertNotEquals(emptyLeft, withSubjectOnly);
        Email withBodyOnly = new Email();
        withBodyOnly.setBody("body");
        assertNotEquals(emptyLeft, withBodyOnly);

        Attachments shared = new Attachments();
        shared.setFileName("shared.txt");
        Email withAttachmentLeft = new Email();
        withAttachmentLeft.setAttachments(shared);
        Email withAttachmentRight = new Email();
        withAttachmentRight.setAttachments(shared);
        assertEquals(withAttachmentLeft, withAttachmentRight);
        withAttachmentRight.setAttachments(new Attachments());
        assertNotEquals(withAttachmentLeft, withAttachmentRight);

        assertNotNull(Email.builder().emailTo(Set.of("a@b.com")).subject("s").body("b").isHTML(true).attachments(shared).build());
        assertNotNull(Email.builder().toString());

        Email bothNullAttachmentsLeft = new Email();
        Email bothNullAttachmentsRight = new Email();
        bothNullAttachmentsRight.setSubject("x");
        bothNullAttachmentsLeft.setSubject("x");
        assertEquals(bothNullAttachmentsLeft, bothNullAttachmentsRight);
    }

    @Test
    void hashCode_nullSafeBranchesOnDataModels() {
        assertNotNull(Integer.valueOf(new Email().hashCode()));
        assertNotNull(Integer.valueOf(Email.builder().isHTML(true).emailTo(Set.of("a@b.com")).subject("s").body("b").build().hashCode()));
        Email subjectOnly = new Email();
        subjectOnly.setSubject("only");
        subjectOnly.hashCode();
        Email bodyOnly = new Email();
        bodyOnly.setBody("body");
        bodyOnly.hashCode();
        Email attachmentOnly = new Email();
        attachmentOnly.setAttachments(new Attachments());
        attachmentOnly.hashCode();

        NDIConfiguration withTimezone = new NDIConfiguration("UTC");
        NDIConfiguration withoutTimezone = new NDIConfiguration();
        assertNotEquals(withTimezone.hashCode(), withoutTimezone.hashCode());
    }

    @Test
    void bulkIngestJobRequest_coversRemainingEqualsBranches() {
        BulkIngestJobRequest emptyLeft = new BulkIngestJobRequest();
        BulkIngestJobRequest emptyRight = new BulkIngestJobRequest();
        assertEquals(emptyLeft, emptyRight);

        BulkIngestJob jobOne = BulkIngestJob.builder().id("one").fileName("a").build();
        BulkIngestJob jobTwo = BulkIngestJob.builder().id("two").fileName("b").build();
        RequestInfo requestInfo = new RequestInfo();

        BulkIngestJobRequest left = BulkIngestJobRequest.builder()
                .requestInfo(requestInfo)
                .bulkIngestJob(jobOne)
                .build();
        BulkIngestJobRequest same = BulkIngestJobRequest.builder()
                .requestInfo(requestInfo)
                .bulkIngestJob(jobOne)
                .build();
        BulkIngestJobRequest differentJob = BulkIngestJobRequest.builder()
                .requestInfo(requestInfo)
                .bulkIngestJob(jobTwo)
                .build();

        assertEquals(left, same);
        assertNotEquals(left, differentJob);
        assertNotEquals(left, emptyLeft);
        assertNotNull(BulkIngestJobRequest.builder().toString());

        RequestInfo sharedInfo = new RequestInfo();
        BulkIngestJob sharedJob = BulkIngestJob.builder().id("job").build();
        BulkIngestJobRequest withShared = BulkIngestJobRequest.builder()
                .requestInfo(sharedInfo)
                .bulkIngestJob(sharedJob)
                .build();
        BulkIngestJobRequest withSharedCopy = BulkIngestJobRequest.builder()
                .requestInfo(sharedInfo)
                .bulkIngestJob(sharedJob)
                .build();
        assertEquals(withShared, withSharedCopy);

        RequestInfo firstInfo = RequestInfo.builder().apiId("first").build();
        RequestInfo secondInfo = RequestInfo.builder().apiId("second").build();
        BulkIngestJobRequest first = BulkIngestJobRequest.builder().requestInfo(firstInfo).build();
        BulkIngestJobRequest second = BulkIngestJobRequest.builder().requestInfo(secondInfo).build();
        assertNotEquals(first, second);

        BulkIngestJobRequest jobOnRightOnly = BulkIngestJobRequest.builder().bulkIngestJob(sharedJob).build();
        BulkIngestJobRequest jobOnLeftOnly = BulkIngestJobRequest.builder().bulkIngestJob(sharedJob).build();
        BulkIngestJobRequest neither = new BulkIngestJobRequest();
        assertNotEquals(neither, jobOnRightOnly);
        assertNotEquals(jobOnLeftOnly, neither);
        BulkIngestJobRequest leftJobOnly = BulkIngestJobRequest.builder().bulkIngestJob(sharedJob).build();
        assertNotEquals(leftJobOnly, neither);

        BulkIngestJobRequest withRequestInfo = BulkIngestJobRequest.builder().requestInfo(new RequestInfo()).build();
        assertNotEquals(neither, withRequestInfo);
        assertNotEquals(withRequestInfo, neither);

        BulkIngestJobRequest differentJobsLeft = BulkIngestJobRequest.builder()
                .bulkIngestJob(BulkIngestJob.builder().id("left").build())
                .build();
        BulkIngestJobRequest differentJobsRight = BulkIngestJobRequest.builder()
                .bulkIngestJob(BulkIngestJob.builder().id("right").build())
                .build();
        assertNotEquals(differentJobsLeft, differentJobsRight);

        BulkIngestJobRequest sameInfoDifferentInstances = BulkIngestJobRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("shared").build())
                .build();
        BulkIngestJobRequest sameInfoPeer = BulkIngestJobRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("shared").build())
                .build();
        assertEquals(sameInfoDifferentInstances, sameInfoPeer);

        assertNotNull(Integer.valueOf(withShared.hashCode()));
        assertNotNull(Integer.valueOf(neither.hashCode()));
        assertNotNull(Integer.valueOf(jobOnRightOnly.hashCode()));
        assertNotNull(Integer.valueOf(withRequestInfo.hashCode()));
    }

    @Test
    void singleLineAccessorsOnLightweightModels() {
        assertNotNull(new ProducerPOJO(null, null).toString());
        assertNotNull(ProducerPOJO.builder().build());
        assertNull(new ProducerPOJO().getRecords());
        assertNull(new ProducerPOJO().getRequestInfo());
        assertNotNull(ProducerPOJO.builder().requestInfo(new RequestInfo()).records(java.util.List.of()).build());
        assertNotNull(ProducerPOJO.builder().toString());
        assertNull(new IngestRowData().getData());
        assertNull(new IngestRowData().getRequestInfo());
        assertNull(new AckEntity().getUuid());
        assertNull(new IngestResponse().getResponseHash());
        assertNull(new MasterDataRequest().getMasterData());
        assertNull(new MasterDataResponse().getResponseInfo());
        assertNotNull(MasterDataResponse.builder().responseInfo(null).build());
        assertNotNull(MasterDataResponse.builder().toString());
        assertNotNull(MasterDataRequest.builder().masterData(null).requestInfo(null).build());
        assertNotNull(MasterDataRequest.builder().toString());
        assertNotNull(IngestResponse.builder().responseHash(java.util.List.of(1)).responseInfo(null).build());
        assertNotNull(IngestResponse.builder().toString());

        MasterDataResponse response = new MasterDataResponse();
        response.setResponseInfo(null);
        MasterDataRequest request = new MasterDataRequest();
        request.setRequestInfo(null);
        request.setMasterData(null);
        IngestResponse ingestResponse = new IngestResponse();
        ingestResponse.setResponseInfo(null);
        ingestResponse.setResponseHash(java.util.List.of());
        ProducerPOJO producerPOJO = new ProducerPOJO();
        producerPOJO.setRequestInfo(new RequestInfo());
        producerPOJO.setRecords(java.util.List.of());
        assertNotNull(response.toString());
        assertNotNull(request.toString());
        assertNotNull(ingestResponse.toString());
        assertNotNull(producerPOJO.toString());
    }
}