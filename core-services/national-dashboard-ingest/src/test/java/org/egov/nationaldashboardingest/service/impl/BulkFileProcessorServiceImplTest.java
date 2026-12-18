package org.egov.nationaldashboardingest.service.impl;

import org.egov.nationaldashboardingest.repository.BulkIngestJobRepository;
import org.egov.nationaldashboardingest.service.BatchIngestionProcessor;
import org.egov.nationaldashboardingest.utils.BulkIngestConstants;
import org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.ExcelStreamingBatchReader;
import org.egov.nationaldashboardingest.utils.S3FileDownloader;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail;
import org.egov.nationaldashboardingest.web.models.BulkIngestJob;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.File;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BulkFileProcessorServiceImplTest {

    @Mock
    private S3FileDownloader s3FileDownloader;
    @Mock
    private ExcelStreamingBatchReader excelStreamingBatchReader;
    @Mock
    private DelimitedStreamingBatchReader delimitedStreamingBatchReader;
    @Mock
    private BatchIngestionProcessor batchIngestionProcessor;
    @Mock
    private BulkIngestJobRepository bulkIngestJobRepository;

    @InjectMocks
    private BulkFileProcessorServiceImpl bulkFileProcessorService;

    @Test
    void skipsInvalidAndCompletedJobs() {
        bulkFileProcessorService.processBulkFile(null);
        BulkIngestInitDetail detail = BulkIngestInitDetail.builder().fileName("done.csv").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("done.csv")).thenReturn(Optional.of(BulkIngestJob.builder()
                .status(BulkIngestConstants.JOB_STATUS_COMPLETED).build()));
        bulkFileProcessorService.processBulkFile(detail);
        verify(bulkIngestJobRepository, never()).save(any());
    }

    @Test
    void skipsInProgressJobAndProcessesExcel() throws Exception {
        BulkIngestInitDetail inProgress = BulkIngestInitDetail.builder().fileName("busy.xlsx").build();
        when(bulkIngestJobRepository.findByFileName("busy.xlsx")).thenReturn(Optional.of(BulkIngestJob.builder()
                .status(BulkIngestConstants.JOB_STATUS_IN_PROGRESS).build()));
        bulkFileProcessorService.processBulkFile(inProgress);
        verify(bulkIngestJobRepository, never()).save(any());

        BulkIngestInitDetail xlsx = BulkIngestInitDetail.builder().fileName("data.xlsx").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("data.xlsx")).thenReturn(Optional.empty());
        File temp = File.createTempFile("bulk", ".xlsx");
        when(s3FileDownloader.downloadFileFromS3("data.xlsx")).thenReturn(temp);
        when(excelStreamingBatchReader.processExcelFileInBatches(eq(temp), any())).thenReturn(2);
        bulkFileProcessorService.processBulkFile(xlsx);
        verify(bulkIngestJobRepository).updateJobStatus(anyString(), eq(BulkIngestConstants.JOB_STATUS_COMPLETED), eq(2), eq(0), anyLong());
        temp.delete();
    }

    @Test
    void processesDelimitedFile() throws Exception {
        BulkIngestInitDetail detail = BulkIngestInitDetail.builder().fileName("data.csv").stateCode("PB").delimiter(",").build();
        when(bulkIngestJobRepository.findByFileName("data.csv")).thenReturn(Optional.empty());
        File temp = File.createTempFile("bulk", ".csv");
        when(s3FileDownloader.downloadFileFromS3("data.csv")).thenReturn(temp);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(temp), eq(","), any())).thenReturn(3);

        bulkFileProcessorService.processBulkFile(detail);
        verify(bulkIngestJobRepository).updateJobStatus(anyString(), eq(BulkIngestConstants.JOB_STATUS_COMPLETED), eq(3), eq(0), anyLong());
        temp.delete();
    }
}