package org.egov.nationaldashboardingest.utils;

import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.GetObjectRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class S3FileDownloader {

    private final ApplicationProperties applicationProperties;

    @SuppressWarnings("java:S6263")
    private AmazonS3 getS3Client() {
        BasicAWSCredentials credentials = new BasicAWSCredentials(
                applicationProperties.getAwsS3AccessKey(),
                applicationProperties.getAwsS3SecretKey());
        return AmazonS3ClientBuilder.standard()
                .withRegion(applicationProperties.getAwsS3Region())
                .withCredentials(new AWSStaticCredentialsProvider(credentials))
                .build();
    }

    public File downloadFileFromS3(String s3Key) {
        try {
            String bucketName = applicationProperties.getAwsS3Bucket();
            log.info("Downloading file from S3 bucket: {}, key: {}", bucketName, s3Key);

            AmazonS3 s3Client = getS3Client();

            String tempFileName = "data_file_" + UUID.randomUUID() + ".xlsx";
            String tempDir = applicationProperties.getBulkIngestTempDir();
            File tempFile = new File(tempDir, tempFileName);

            s3Client.getObject(new GetObjectRequest(bucketName, s3Key), tempFile);

            log.info("Successfully downloaded S3 object to local temp file: {}, size: {} bytes",
                    tempFile.getAbsolutePath(), tempFile.length());

            return tempFile;
        } catch (Exception e) {
            log.error("Failed to download file from S3 for key: {}", s3Key, e);
            throw new CustomException("EG_NDI_S3_DOWNLOAD_ERR", "Failed to download file from S3: " + e.getMessage());
        }
    }
}