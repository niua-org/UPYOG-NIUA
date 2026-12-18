package org.egov.nationaldashboardingest.utils;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class S3FileDownloaderTest {

    @Test
    void downloadFailsWithInvalidCredentials() {
        ApplicationProperties props = new ApplicationProperties();
        props.setAwsS3AccessKey("key");
        props.setAwsS3SecretKey("secret");
        props.setAwsS3Region("ap-south-1");
        props.setAwsS3Bucket("bucket");
        props.setBulkIngestTempDir(System.getProperty("java.io.tmpdir"));

        S3FileDownloader downloader = new S3FileDownloader(props);
        assertThrows(CustomException.class, () -> downloader.downloadFileFromS3("missing.xlsx"));
    }
}