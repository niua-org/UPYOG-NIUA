package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.config.FamilyConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;

/**
 * Default implementation of {@link FileStoreClient} interacting with UPYOG filestore.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class FileStoreClientImpl implements FileStoreClient {

    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyConfiguration configuration;

    /**
     * Constructs a FileStoreClientImpl with ServiceRequestRepository and FamilyConfiguration dependencies.
     *
     * @param serviceRequestRepository HTTP request repository for calls to egov-filestore
     * @param configuration            family service configuration for filestore URLs and paths
     */
    @Autowired
    public FileStoreClientImpl(ServiceRequestRepository serviceRequestRepository, FamilyConfiguration configuration) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.configuration = configuration;
    }

    /**
     * Validates whether a file exists in the UPYOG FileStore for the given tenant and fileStoreId.
     *
     * @param tenantId tenant identifier representing the city/state jurisdiction
     * @param fileStoreId unique identifier of the uploaded document in FileStore
     * @return true if the document URL is resolved from FileStore; false otherwise
     * @throws CustomException if filestore configuration is missing or remote lookup fails
     */
    @Override
    public boolean validateFileExists(String tenantId, String fileStoreId) {
        return resolveFileUrl(tenantId, fileStoreId).isPresent();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public Optional<String> resolveFileUrl(String tenantId, String fileStoreId) {
        if (StringUtils.isBlank(fileStoreId)) {
            return Optional.empty();
        }

        if (configuration == null || StringUtils.isBlank(configuration.getFileStoreHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.filestore.host is not configured");
        }
        if (StringUtils.isBlank(configuration.getFileStoreUrlPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.filestore.url.path is not configured");
        }

        String stateTenant = tenantId != null && tenantId.contains(".") ? tenantId.split("\\.")[0] : tenantId;
        String url = configuration.getFileStoreHost() + configuration.getFileStoreUrlPath()
                + "?tenantId=" + stateTenant + "&fileStoreIds=" + fileStoreId;

        log.debug("[UPYOG-FILESTORE-CLIENT] Resolving fileStoreId: {} via URL: {}", fileStoreId, url);

        try {
            Map<String, Object> response = serviceRequestRepository.getResult(url, Map.class);
            if (response != null && response.containsKey(fileStoreId)) {
                String fileUrl = (String) response.get(fileStoreId);
                return StringUtils.isNotBlank(fileUrl) ? Optional.of(fileUrl) : Optional.empty();
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.error("[UPYOG-FILESTORE-CLIENT] filestore lookup failed: {}", e.getMessage(), e);
            throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND, "Failed to verify document in filestore: " + e.getMessage());
        }

        return Optional.empty();
    }
}
