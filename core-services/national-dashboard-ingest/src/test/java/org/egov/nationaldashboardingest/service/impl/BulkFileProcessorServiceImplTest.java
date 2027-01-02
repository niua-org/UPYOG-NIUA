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
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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
        when(excelStreamingBatchReader.processExcelFileInBatches(eq(temp), any())).thenAnswer(invocation -> {
            java.util.function.Consumer<java.util.List<org.egov.nationaldashboardingest.web.models.IngestRowData>> consumer =
                    invocation.getArgument(1);
            consumer.accept(java.util.List.of());
            return 2;
        });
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
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(temp), eq(","), any())).thenAnswer(invocation -> {
            java.util.function.Consumer<java.util.List<org.egov.nationaldashboardingest.web.models.IngestRowData>> consumer =
                    invocation.getArgument(2);
            consumer.accept(java.util.List.of());
            return 3;
        });

        bulkFileProcessorService.processBulkFile(detail);
        verify(bulkIngestJobRepository).updateJobStatus(anyString(), eq(BulkIngestConstants.JOB_STATUS_COMPLETED), eq(3), eq(0), anyLong());
        temp.delete();
    }

    @Test
    void handlesDelimitedErrorsAndFileTypeOverride() throws Exception {
        BulkIngestInitDetail byType = BulkIngestInitDetail.builder().fileName("plain.dat").fileType("TEXT").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("plain.dat")).thenReturn(Optional.empty());
        File temp = File.createTempFile("plain", ".dat");
        when(s3FileDownloader.downloadFileFromS3("plain.dat")).thenReturn(temp);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(temp), isNull(), any())).thenAnswer(invocation -> {
            invocation.getArgument(2, java.util.function.Consumer.class).accept(java.util.List.of());
            return 1;
        });
        bulkFileProcessorService.processBulkFile(byType);
        verify(delimitedStreamingBatchReader).processDelimitedFileInBatches(eq(temp), isNull(), any());

        BulkIngestInitDetail failing = BulkIngestInitDetail.builder().fileName("broken.psv").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("broken.psv")).thenReturn(Optional.empty());
        File psv = File.createTempFile("broken", ".psv");
        when(s3FileDownloader.downloadFileFromS3("broken.psv")).thenReturn(psv);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(psv), isNull(), any()))
                .thenAnswer(invocation -> {
                    invocation.getArgument(2, java.util.function.Consumer.class).accept(java.util.List.of());
                    throw new RuntimeException("broken stream");
                });
        bulkFileProcessorService.processBulkFile(failing);
        verify(bulkIngestJobRepository).updateJobStatus(anyString(), eq(BulkIngestConstants.JOB_STATUS_FAILED), eq(0), eq(0), anyLong());
        temp.delete();
        psv.delete();
    }

    @Test
    void routesExcelForNonDelimitedExtensionAndWarnsWhenDeleteFails() throws Exception {
        BulkIngestInitDetail xlsx = BulkIngestInitDetail.builder().fileName("report.dat").fileType("XLSX").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("report.dat")).thenReturn(Optional.empty());
        java.io.File locked = File.createTempFile("locked", ".dat");
        locked.setReadable(true, false);
        locked.setWritable(false, false);
        when(s3FileDownloader.downloadFileFromS3("report.dat")).thenReturn(locked);
        when(excelStreamingBatchReader.processExcelFileInBatches(eq(locked), any())).thenReturn(0);
        bulkFileProcessorService.processBulkFile(xlsx);
        locked.setWritable(true, false);
        locked.delete();
        verify(excelStreamingBatchReader).processExcelFileInBatches(eq(locked), any());

        BulkIngestInitDetail txtExt = BulkIngestInitDetail.builder().fileName("notes.txt").stateCode("PB").build();
        when(bulkIngestJobRepository.findByFileName("notes.txt")).thenReturn(Optional.empty());
        File txt = File.createTempFile("notes", ".txt");
        when(s3FileDownloader.downloadFileFromS3("notes.txt")).thenReturn(txt);
        when(delimitedStreamingBatchReader.processDelimitedFileInBatches(eq(txt), isNull(), any())).thenReturn(1);
        bulkFileProcessorService.processBulkFile(txtExt);
        verify(delimitedStreamingBatchReader).processDelimitedFileInBatches(eq(txt), isNull(), any());
        txt.delete();
    }

    @Test
    void deleteTempFileWarnsWhenDeletionFails() {
        ReflectionTestUtils.invokeMethod(bulkFileProcessorService, "deleteTempFile", new Object[] { null });
        File missing = mock(File.class);
        when(missing.exists()).thenReturn(false);
        ReflectionTestUtils.invokeMethod(bulkFileProcessorService, "deleteTempFile", missing);

        File broken = mock(File.class);
        when(broken.exists()).thenReturn(true);
        when(broken.toPath()).thenThrow(new RuntimeException("no path"));
        when(broken.getAbsolutePath()).thenReturn("/tmp/broken");
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(bulkFileProcessorService, "deleteTempFile", broken));
    }
}