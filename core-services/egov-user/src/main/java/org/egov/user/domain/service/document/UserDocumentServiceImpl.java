package org.egov.user.domain.service.document;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.UserDocument;
import org.egov.user.persistence.repository.FileStoreRepository;
import org.egov.user.persistence.repository.IdGenRepository;
import org.egov.user.persistence.repository.UserDocumentRepository;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.document.UserDocumentRequest;
import org.egov.user.web.contract.document.UserDocumentSearchCriteria;
import org.egov.user.domain.service.utils.UserConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.egov.user.config.UserConfiguration;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of {@link UserDocumentService} handling citizen document attachments and egov-filestore resolution.
 */
@Service
@Slf4j
public class UserDocumentServiceImpl implements UserDocumentService {

    private final UserDocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final FileStoreRepository fileStoreRepository;
    private final UserConfiguration userConfiguration;
    private final IdGenRepository idGenRepository;

    /**
     * Primary constructor injecting repositories and configuration properties.
     *
     * @param documentRepository  repository for user document persistence
     * @param userRepository      repository for user lookups
     * @param fileStoreRepository repository for file store download URL resolution
     * @param userConfiguration   application configuration properties
     * @param idGenRepository     repository for generating formatted document IDs via idgen
     */
    @Autowired
    public UserDocumentServiceImpl(UserDocumentRepository documentRepository,
                                  UserRepository userRepository,
                                  FileStoreRepository fileStoreRepository,
                                  @Autowired(required = false) UserConfiguration userConfiguration,
                                  @Autowired(required = false) IdGenRepository idGenRepository) {
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.fileStoreRepository = fileStoreRepository;
        this.userConfiguration = userConfiguration;
        this.idGenRepository = idGenRepository;
    }

    /**
     * Constructor without idGenRepository.
     *
     * @param documentRepository  repository for user document persistence
     * @param userRepository      repository for user lookups
     * @param fileStoreRepository repository for file store download URL resolution
     * @param userConfiguration   application configuration properties
     */
    public UserDocumentServiceImpl(UserDocumentRepository documentRepository,
                                  UserRepository userRepository,
                                  FileStoreRepository fileStoreRepository,
                                  UserConfiguration userConfiguration) {
        this(documentRepository, userRepository, fileStoreRepository, userConfiguration, null);
    }

    /**
     * Testing constructor without userConfiguration and idGenRepository.
     *
     * @param documentRepository  repository for user document persistence
     * @param userRepository      repository for user lookups
     * @param fileStoreRepository repository for file store download URL resolution
     */
    /**
     * Backward-compatible constructor for {@link UserDocumentServiceImpl} without IDGen or configuration dependencies.
     *
     * @param documentRepository the repository handling user document persistence
     * @param userRepository     the repository handling user entity lookups
     * @param fileStoreRepository the client repository communicating with egov-filestore
     */
    public UserDocumentServiceImpl(UserDocumentRepository documentRepository,
                                  UserRepository userRepository,
                                  FileStoreRepository fileStoreRepository) {
        this(documentRepository, userRepository, fileStoreRepository, null, null);
    }

    /**
     * Creates and persists new citizen identity and municipal document records.
     *
     * @param request the document request payload containing document items and user identity
     * @return list of newly created and persisted {@link UserDocument} domain instances
     */
    @Override
    public List<UserDocument> createDocuments(UserDocumentRequest request) {
        if (request == null || CollectionUtils.isEmpty(request.getEffectiveDocuments())) {
            log.error("[USER-DOC-SERVICE] Create documents failed: request or documents list is empty");
            throw new CustomException(UserConstants.ERROR_INVALID_DOCUMENTS_REQUEST, UserConstants.MSG_DOCUMENTS_PAYLOAD_EMPTY);
        }

        String resolvedUuid = resolveUserUuid(request);
        Long resolvedUserId = request.getUserId();
        if (resolvedUserId == null && !CollectionUtils.isEmpty(request.getEffectiveDocuments())) {
            resolvedUserId = request.getEffectiveDocuments().get(0).getUserId();
        }
        if (StringUtils.isBlank(resolvedUuid) && resolvedUserId != null) {
            resolvedUuid = userRepository.getUuidByUserId(resolvedUserId);
        }
        if (StringUtils.isBlank(resolvedUuid)) {
            throw new CustomException(UserConstants.ERROR_USER_UUID_REQUIRED, UserConstants.MSG_DOCUMENT_USER_UUID_MANDATORY);
        }

        String userTenant = null;
        try {
            userTenant = userRepository.getTenantIdByUuid(resolvedUuid);
        } catch (Exception e) {
            log.trace("[USER-DOC-SERVICE] Could not resolve tenant by userUuid: {}", e.getMessage());
        }
        if (StringUtils.isBlank(userTenant) && resolvedUserId != null) {
            userTenant = userRepository.getTenantIdByUserId(resolvedUserId);
        }
        String defaultTenant = resolveDefaultTenant(userTenant, request);
        String operatorUuid = resolveOperatorUuid(request.getRequestInfo(), resolvedUuid);

        log.info("[USER-DOC-SERVICE] Creating {} document(s) for userUuid: {}, tenant: {}",
                request.getEffectiveDocuments().size(), resolvedUuid, defaultTenant);

        List<UserDocument> createdList = new ArrayList<>();
        for (UserDocument doc : request.getEffectiveDocuments()) {
            if (resolvedUserId != null) {
                doc.setUserId(resolvedUserId);
            }
            doc.setUserUuid(resolvedUuid);
            if (StringUtils.isNotBlank(userTenant)) {
                doc.setTenantId(userTenant);
            } else if (StringUtils.isBlank(doc.getTenantId())) {
                doc.setTenantId(defaultTenant);
            }

            validateDocumentAttributes(doc);
            if (StringUtils.isBlank(doc.getId())) {
                doc.setId(generateDocumentIdOrDefault(request.getRequestInfo(), defaultTenant));
            }
            doc.setCreatedBy(operatorUuid);
            doc.setLastModifiedBy(operatorUuid);
            doc.setDocumentUid(maskSensitiveUid(doc.getDocumentType(), doc.getDocumentUid()));

            UserDocument saved = documentRepository.create(doc);
            saved.setUserUuid(resolvedUuid);
            createdList.add(saved);
        }

        log.info("[USER-DOC-SERVICE] Successfully persisted {} document(s) for userUuid: {}",
                createdList.size(), resolvedUuid);
        return createdList;
    }

    /**
     * Updates an existing citizen document record with new metadata or verification status.
     *
     * @param request the document request containing the modified document attributes
     * @return the updated {@link UserDocument} record
     */
    @Override
    public UserDocument updateDocument(UserDocumentRequest request) {
        if (request == null || request.getDocument() == null) {
            log.error("[USER-DOC-SERVICE] Update document failed: request or document body is null");
            throw new CustomException(UserConstants.ERROR_INVALID_DOCUMENT_REQUEST, UserConstants.MSG_DOCUMENT_BODY_NULL);
        }

        UserDocument doc = request.getDocument();
        if (StringUtils.isBlank(doc.getId())) {
            log.error("[USER-DOC-SERVICE] Update document failed: document id is missing");
            throw new CustomException(UserConstants.ERROR_DOCUMENT_ID_REQUIRED, UserConstants.MSG_DOCUMENT_ID_REQUIRED);
        }

        UserDocumentSearchCriteria criteria = UserDocumentSearchCriteria.builder()
                .id(doc.getId())
                .build();
        List<UserDocument> existing = documentRepository.search(criteria);
        if (CollectionUtils.isEmpty(existing)) {
            log.error("[USER-DOC-SERVICE] Document not found with ID: {}", doc.getId());
            throw new CustomException(UserConstants.ERROR_DOCUMENT_NOT_FOUND, UserConstants.MSG_DOCUMENT_NOT_FOUND_PREFIX + doc.getId());
        }

        UserDocument existingDoc = existing.get(0);
        String operatorUuid = resolveOperatorUuid(request.getRequestInfo(), existingDoc.getUserUuid());

        // SCD Type 2 Soft-versioning:
        // 1. Soft-deactivate the previous document version
        log.info("[USER-DOC-SERVICE] Soft-deactivating previous document ID: {} for userUuid: {}", existingDoc.getId(), existingDoc.getUserUuid());
        documentRepository.delete(existingDoc.getId(), operatorUuid);

        // 2. Insert new active document record with updated attributes
        if (StringUtils.isBlank(doc.getTenantId())) {
            doc.setTenantId(existingDoc.getTenantId());
        }
        validateDocumentAttributes(doc);
        doc.setId(generateDocumentIdOrDefault(request.getRequestInfo(), doc.getTenantId()));
        doc.setUserId(existingDoc.getUserId());
        String userUuid = resolveUserUuid(request);
        if (StringUtils.isBlank(userUuid)) {
            userUuid = existingDoc.getUserUuid();
        }
        if (StringUtils.isBlank(userUuid) && existingDoc.getUserId() != null) {
            userUuid = userRepository.getUuidByUserId(existingDoc.getUserId());
        }
        doc.setUserUuid(userUuid);
        doc.setActive(true);
        doc.setCreatedBy(operatorUuid);
        doc.setLastModifiedBy(operatorUuid);
        doc.setDocumentUid(maskSensitiveUid(doc.getDocumentType(), doc.getDocumentUid()));

        UserDocument saved = documentRepository.create(doc);
        saved.setUserUuid(userUuid);
        log.info("[USER-DOC-SERVICE] Successfully persisted new active document version ID: {} for userUuid: {}",
                saved.getId(), userUuid);

        return saved;
    }

    /**
     * Searches citizen documents matching criteria and enriches results with egov-filestore URLs.
     *
     * @param criteria    the filter criteria including userId, userUuid, documentType, and tenantId
     * @param requestInfo standard UPYOG request metadata envelope
     * @return list of matching {@link UserDocument} records
     */
    @Override
    public List<UserDocument> searchDocuments(UserDocumentSearchCriteria criteria, RequestInfo requestInfo) {
        if (criteria == null) {
            log.error("[USER-DOC-SERVICE] Search documents failed: criteria is null");
            throw new CustomException(UserConstants.ERROR_INVALID_SEARCH_CRITERIA, UserConstants.MSG_DOCUMENT_SEARCH_CRITERIA_NULL);
        }

        log.info("[USER-DOC-SERVICE] Searching documents: userId={}, userUuid={}, docType={}, tenantId={}",
                criteria.getUserId(), criteria.getUserUuid(), criteria.getDocumentType(), criteria.getTenantId());

        List<UserDocument> documents = documentRepository.search(criteria);
        if (CollectionUtils.isEmpty(documents)) {
            return Collections.emptyList();
        }

        if (Boolean.TRUE.equals(criteria.getActive())) {
            documents = documents.stream()
                    .filter(d -> d.getActive() == null || Boolean.TRUE.equals(d.getActive()))
                    .toList();
        } else if (Boolean.FALSE.equals(criteria.getActive())) {
            documents = documents.stream()
                    .filter(d -> Boolean.FALSE.equals(d.getActive()))
                    .toList();
        }

        for (UserDocument d : documents) {
            if (StringUtils.isBlank(d.getUserUuid())) {
                if (StringUtils.isNotBlank(criteria.getUserUuid())) {
                    d.setUserUuid(criteria.getUserUuid());
                } else if (d.getUserId() != null) {
                    d.setUserUuid(userRepository.getUuidByUserId(d.getUserId()));
                }
            }
        }

        // Enrich with egov-filestore URLs
        enrichFileStoreUrls(documents, criteria.getTenantId());
        return documents;
    }

    /**
     * Soft-deletes a citizen document by updating active status to false.
     *
     * @param request the document request identifying document to delete
     * @return the deleted {@link UserDocument} record with active=false
     */
    @Override
    public UserDocument deleteDocument(UserDocumentRequest request) {
        if (request == null) {
            log.error("[USER-DOC-SERVICE] Delete document failed: request is null");
            throw new CustomException(UserConstants.ERROR_INVALID_DOCUMENT_REQUEST, UserConstants.MSG_DOCUMENT_DELETE_REQUEST_NULL);
        }

        String documentId = resolveDocumentId(request);

        if (StringUtils.isBlank(documentId)) {
            log.error("[USER-DOC-SERVICE] Delete document failed: documentId is missing");
            throw new CustomException(UserConstants.ERROR_DOCUMENT_ID_REQUIRED, UserConstants.MSG_DOCUMENT_DELETE_ID_REQUIRED);
        }

        UserDocumentSearchCriteria criteria = UserDocumentSearchCriteria.builder()
                .id(documentId)
                .build();
        List<UserDocument> existing = documentRepository.search(criteria);
        if (CollectionUtils.isEmpty(existing)) {
            log.error("[USER-DOC-SERVICE] Document not found with ID: {}", documentId);
            throw new CustomException(UserConstants.ERROR_DOCUMENT_NOT_FOUND, UserConstants.MSG_DOCUMENT_NOT_FOUND_PREFIX + documentId);
        }

        String operatorUuid = resolveOperatorUuid(request.getRequestInfo(), existing.get(0).getUserUuid());
        log.info("[USER-DOC-SERVICE] Soft-deleting document ID: {}", documentId);
        documentRepository.delete(documentId, operatorUuid);

        UserDocument doc = existing.get(0);
        doc.setActive(false);
        if (StringUtils.isBlank(doc.getUserUuid()) && doc.getUserId() != null) {
            doc.setUserUuid(userRepository.getUuidByUserId(doc.getUserId()));
        }
        return doc;
    }

    /**
     * Validates that required document attributes (documentType, filestoreId) are present and valid.
     *
     * @param doc the user document to validate
     * @throws CustomException if required attributes are missing
     */
    private void validateDocumentAttributes(UserDocument doc) {
        if (StringUtils.isBlank(doc.getDocumentType())) {
            throw new CustomException(UserConstants.ERROR_DOCUMENT_TYPE_REQUIRED, UserConstants.MSG_DOCUMENT_TYPE_MANDATORY);
        }
        if (StringUtils.isBlank(doc.getFilestoreId())) {
            throw new CustomException(UserConstants.ERROR_FILESTORE_ID_REQUIRED, UserConstants.MSG_FILESTORE_ID_MANDATORY);
        }
        validateFileStoreId(doc.getTenantId(), doc.getFilestoreId());
    }

    /**
     * Verifies that the provided filestoreId exists in egov-filestore service for the given tenant.
     *
     * @param tenantId    tenant identifier
     * @param fileStoreId filestore identifier to verify
     * @throws CustomException if filestoreId is verified to not exist
     */
    private void validateFileStoreId(String tenantId, String fileStoreId) {
        if (StringUtils.isBlank(fileStoreId) || fileStoreRepository == null) {
            return;
        }
        if (userConfiguration != null && Boolean.FALSE.equals(userConfiguration.getFilestoreValidationEnabled())) {
            log.info("[USER-DOC-SERVICE] filestore.validation.enabled is false; skipping strict filestore validation for fileStoreId: {}", fileStoreId);
            return;
        }
        try {
            String tenant = resolveTenant(tenantId);
            Map<String, String> urlMap = fileStoreRepository.getUrlByFileStoreId(tenant, Collections.singletonList(fileStoreId));
            if (urlMap == null || !urlMap.containsKey(fileStoreId) || StringUtils.isBlank(urlMap.get(fileStoreId))) {
                log.error("[USER-DOC-SERVICE] Invalid filestoreId: {} not found in egov-filestore for tenant: {}", fileStoreId, tenant);
                throw new CustomException(UserConstants.ERROR_FILESTORE_NOT_FOUND, UserConstants.MSG_FILESTORE_NOT_FOUND + fileStoreId);
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.warn("[USER-DOC-SERVICE] Could not verify filestoreId {} against egov-filestore ({}: {}). Skipping strict validation in unreachable environment.",
                    fileStoreId, e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /**
     * Resolves the root state-level tenant identifier from a given ULB or compound tenant ID.
     *
     * @param tenantId compound or specific tenant ID (e.g., "pb.amritsar")
     * @return the top-level state tenant ID (e.g., "pb")
     */
    private String resolveTenant(String tenantId) {
        if (StringUtils.isNotBlank(tenantId)) {
            return tenantId.contains(".") ? tenantId.split("\\.")[0] : tenantId.trim();
        }
        if (userConfiguration != null && StringUtils.isNotBlank(userConfiguration.getStateLevelTenantId())) {
            return userConfiguration.getStateLevelTenantId().trim();
        }
        log.error("[USER-DOC-SERVICE] Tenant ID cannot be determined: state-level tenant ID is not configured");
        throw new CustomException(UserConstants.ERROR_TENANT_ID_REQUIRED, UserConstants.MSG_TENANT_ID_UNDETERMINED);
    }

    /**
     * Calls egov-filestore to retrieve pre-signed temporary download URLs for all attached documents.
     *
     * @param documents        list of user documents to enrich
     * @param fallbackTenantId tenant ID to use if document lacks explicit tenant
     */
    private void enrichFileStoreUrls(List<UserDocument> documents, String fallbackTenantId) {
        try {
            String tenantId = StringUtils.isNotBlank(fallbackTenantId)
                    ? fallbackTenantId
                    : documents.get(0).getTenantId();

            List<String> fileStoreIds = documents.stream()
                    .map(UserDocument::getFilestoreId)
                    .filter(StringUtils::isNotBlank)
                    .distinct()
                    .toList();

            if (!CollectionUtils.isEmpty(fileStoreIds)) {
                Map<String, String> urlMap = fileStoreRepository.getUrlByFileStoreId(tenantId, fileStoreIds);
                if (urlMap != null) {
                    documents.forEach(doc -> {
                        if (doc.getFilestoreId() != null && urlMap.containsKey(doc.getFilestoreId())) {
                            doc.setFileStoreUrl(urlMap.get(doc.getFilestoreId()));
                        }
                    });
                }
            }
        } catch (Exception e) {
            log.warn("[USER-DOC-SERVICE] Could not resolve filestore URLs from egov-filestore: {}", e.getMessage());
        }
    }

    /**
     * Resolves the numeric internal user ID from the document request using UUID or direct userId.
     *
     * @param request the document request
     * @return numeric user ID
     * @throws CustomException if user cannot be found
     */
    private Long resolveUserId(UserDocumentRequest request) {
        String userUuid = resolveUserUuid(request);
        if (StringUtils.isNotBlank(userUuid)) {
            Long resolved = userRepository.getUserIdByUuid(userUuid);
            if (resolved != null) {
                return resolved;
            }
            log.error("[USER-DOC-SERVICE] User not found with uuid: {}", userUuid);
            throw new CustomException(UserConstants.ERROR_USER_NOT_FOUND, "No user found with uuid: " + userUuid);
        }
        if (request.getUserId() != null) {
            return request.getUserId();
        }
        if (!CollectionUtils.isEmpty(request.getEffectiveDocuments()) && request.getEffectiveDocuments().get(0).getUserId() != null) {
            return request.getEffectiveDocuments().get(0).getUserId();
        }
        throw new CustomException(UserConstants.ERROR_USER_UUID_REQUIRED, UserConstants.MSG_DOCUMENT_USER_UUID_MANDATORY);
    }

    /**
     * Extracts citizen UUID from the request envelope or nested documents.
     *
     * @param request the document request envelope
     * @return citizen UUID string or null
     */
    private String resolveUserUuid(UserDocumentRequest request) {
        if (request == null) return null;
        if (StringUtils.isNotBlank(request.getUuid())) {
            return request.getUuid();
        }
        if (StringUtils.isNotBlank(request.getUserUuid())) {
            return request.getUserUuid();
        }
        if (!CollectionUtils.isEmpty(request.getEffectiveDocuments())) {
            for (UserDocument doc : request.getEffectiveDocuments()) {
                if (doc != null && StringUtils.isNotBlank(doc.getUserUuid())) {
                    return doc.getUserUuid();
                }
            }
        }
        return null;
    }

    /**
     * Resolves the operator / creator UUID from RequestInfo or defaults to fallback UUID.
     *
     * @param requestInfo request metadata containing operator context
     * @param fallback    fallback UUID if operator context is absent
     * @return operator user UUID string
     */
    private String resolveOperatorUuid(RequestInfo requestInfo, String fallback) {
        return (requestInfo != null && requestInfo.getUserInfo() != null && StringUtils.isNotBlank(requestInfo.getUserInfo().getUuid()))
                ? requestInfo.getUserInfo().getUuid().trim()
                : fallback;
    }

    /**
     * Resolves an IDGen-formatted user document ID or falls back to standard UUID if IDGen is unconfigured or unavailable.
     *
     * @param requestInfo request context
     * @param tenantId    tenant identifier
     * @return generated document identifier
     */
    private String generateDocumentIdOrDefault(RequestInfo requestInfo, String tenantId) {
        if (idGenRepository != null) {
            try {
                String generatedId = idGenRepository.generateUserDocumentId(requestInfo, tenantId);
                if (StringUtils.isNotBlank(generatedId)) {
                    return generatedId;
                }
            } catch (Exception e) {
                log.warn("[USER-DOC-SERVICE] IdGen failed to generate user document ID, falling back to UUID: {}", e.getMessage());
            }
        }
        return UUID.randomUUID().toString();
    }

    /**
     * Masks sensitive document identifiers (such as Aadhaar numbers) showing only the last 4 digits.
     *
     * @param docType type of document (e.g. AADHAAR)
     * @param uid     raw document identifier
     * @return masked document identifier
     */
    private String maskSensitiveUid(String docType, String uid) {
        if (StringUtils.isBlank(uid)) return null;
        if ("AADHAAR".equalsIgnoreCase(docType)) {
            String clean = uid.replaceAll("\\s+", "");
            return "XXXXXXXX" + (clean.length() >= 4 ? clean.substring(clean.length() - 4) : "****");
        }
        return uid;
    }

    private static String resolveDefaultTenant(String userTenant, UserDocumentRequest request) {
        if (StringUtils.isNotBlank(userTenant)) {
            return userTenant;
        }
        if (StringUtils.isNotBlank(request.getTenantId())) {
            return request.getTenantId();
        }
        return UserConstants.DEFAULT_TENANT_ID;
    }

    private static String resolveDocumentId(UserDocumentRequest request) {
        if (StringUtils.isNotBlank(request.getDocumentId())) {
            return request.getDocumentId();
        }
        if (request.getDocument() != null) {
            return request.getDocument().getId();
        }
        return null;
    }
}
