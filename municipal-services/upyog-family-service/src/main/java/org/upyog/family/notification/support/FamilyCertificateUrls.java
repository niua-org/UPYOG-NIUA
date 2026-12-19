package org.upyog.family.notification.support;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.web.contract.Family;

import java.util.Locale;
import java.util.Optional;

/**
 * Resolves the downloadable family certificate URL for approved applications.
 */
@Slf4j
public final class FamilyCertificateUrls {

    private FamilyCertificateUrls() {
    }

    /**
     * @param family           approved family event payload
     * @param fileStoreClient  filestore client used to resolve {@code familyCertificateId} when it is a file store id
     * @param settings         notification settings (log tag)
     * @return HTTPS download URL when resolvable; empty when not approved, id missing, or lookup fails
     */
    public static String certificateUrl(Family family, FileStoreClient fileStoreClient, NotificationSettings settings) {
        if (family == null || StringUtils.isBlank(family.getApplicationStatus())) {
            return "";
        }
        if (!"APPROVED".equals(family.getApplicationStatus().trim().toUpperCase(Locale.ROOT))) {
            return "";
        }
        String certificateRef = StringUtils.trimToEmpty(family.getFamilyCertificateId());
        if (certificateRef.isEmpty()) {
            return "";
        }
        if (certificateRef.startsWith("http://") || certificateRef.startsWith("https://")) {
            return certificateRef;
        }
        if (fileStoreClient == null || StringUtils.isBlank(family.getTenantId())) {
            return "";
        }
        try {
            Optional<String> url = fileStoreClient.resolveFileUrl(family.getTenantId(), certificateRef);
            return url.orElse("");
        } catch (Exception ex) {
            log.warn("{} Unable to resolve certificate URL for family {}: {}",
                    settings != null ? settings.resolvedLogTag() : "[NOTIFICATION]",
                    family.getFamilyId(), ex.getMessage());
            return "";
        }
    }
}