package org.upyog.family.notification.support;

import org.junit.jupiter.api.Test;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.web.contract.Family;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FamilyCertificateUrlsTest {

    @Test
    void usesHttpsValueWhenCertificateIdIsAlreadyAUrl() {
        Family family = Family.builder()
                .tenantId("pg.citya")
                .applicationStatus("APPROVED")
                .familyCertificateId("https://cdn.example/cert.pdf")
                .build();

        assertEquals("https://cdn.example/cert.pdf",
                FamilyCertificateUrls.certificateUrl(family, mock(FileStoreClient.class), new NotificationSettings()));
    }

    @Test
    void resolvesFilestoreIdForApprovedFamily() {
        FileStoreClient fileStoreClient = mock(FileStoreClient.class);
        when(fileStoreClient.resolveFileUrl("pg.citya", "store-1"))
                .thenReturn(Optional.of("https://filestore/cert"));

        Family family = Family.builder()
                .tenantId("pg.citya")
                .applicationStatus("APPROVED")
                .familyCertificateId("store-1")
                .build();

        assertEquals("https://filestore/cert",
                FamilyCertificateUrls.certificateUrl(family, fileStoreClient, new NotificationSettings()));
    }
}